package com.crowleysimon.gallery.ui.screens.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SlideshowRules
import com.crowleysimon.gallery.domain.ZoomRules
import com.crowleysimon.gallery.domain.ZoomState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ViewerUiState(
    val item: MediaItem? = null,
    val index: Int = 0,
    val count: Int = 0,
    val zoom: ZoomState = ZoomRules.fit(),
    val chromeVisible: Boolean = true,
    val slideshow: Boolean = false,
    val loading: Boolean = true,
    val rotationQuarterTurns: Int = 0,
    val video: VideoPlayerState = VideoPlayerState(),
    val isFavorite: Boolean = false,
    val isExternal: Boolean = false,
)

/**
 * Walks the same sequence the grid shows. Photos and albums are windowed in
 * 200-item pages; Favorites and Search are materialised sequences with no
 * further paging. The route calls [start] on every (re)entry, which is what
 * makes a process-death restore reload from the saved URI.
 *
 * All state and player mutation happens on the main dispatcher. Repository and
 * settings reads are pushed to [ioDispatcher] and their results are applied
 * back on Main, because Media3's player is main-thread confined.
 */
@HiltViewModel
class ViewerViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val favorites: FavoritesRepository,
    private val settings: SettingsStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val videoPlayers: VideoPlayerFactory,
    private val deleteCoordinator: DeleteCoordinator,
    private val messageStore: MessageStore,
) : ViewModel() {
    private val _state = MutableStateFlow(ViewerUiState())
    val state: StateFlow<ViewerUiState> = _state.asStateFlow()

    private val _currentVideoPlayer = MutableStateFlow<VideoPlayer?>(null)
    val currentVideoPlayer: StateFlow<VideoPlayer?> = _currentVideoPlayer.asStateFlow()

    private val slideshowController = SlideshowController(
        settings.slideshowSeconds.map { SlideshowRules.intervalMillis(it) },
    )

    private var loaded: List<MediaItem> = emptyList()
    private var sequenceQuery: LibraryQuery? = null
    private var generation = 0
    private var loadJob: Job? = null
    private var pagingJob: Job? = null
    private var videoStateJob: Job? = null
    private var paging = false
    private var active = false
    private var externalSource = false

    init {
        observeFavorites()
        observeDeleteResults()
        observeRepository()
    }

    fun start(
        source: ViewerSource,
        startUri: String,
        autoplayVideo: Boolean = false,
        startSlideshow: Boolean = false,
    ) {
        val normalizedSource = ViewerSource.parse(source.raw)
        active = true
        externalSource = normalizedSource.isExternal
        val requestGeneration = ++generation
        loadJob?.cancel()
        pagingJob?.cancel()
        paging = false
        slideshowController.stop()
        releaseVideo()
        loaded = emptyList()
        sequenceQuery = null
        _state.value = ViewerUiState(loading = true, isExternal = externalSource)

        loadJob = viewModelScope.launch {
            val sequence = withContext(ioDispatcher) {
                loadSequence(normalizedSource, startUri)
            }
            if (requestGeneration != generation) return@launch

            loaded = sequence.items
            sequenceQuery = sequence.query
            val item = sequence.items.getOrNull(sequence.index)
            _state.value = ViewerUiState(
                item = item,
                index = sequence.index.coerceAtLeast(0),
                count = sequence.count,
                loading = false,
                isExternal = externalSource,
            )
            prepareVideo(item, autoplay = autoplayVideo)
            syncFavorite(item?.uri)
            if (startSlideshow && !externalSource && item?.type == MediaType.IMAGE) {
                beginSlideshow()
            }
        }
    }

    fun next() {
        if (_state.value.slideshow) slideshowMove(1) else move(1)
    }

    fun previous() {
        if (_state.value.slideshow) slideshowMove(-1) else move(-1)
    }

    fun toggleZoom() {
        _state.update {
            it.copy(zoom = if (it.zoom.scale <= 1f) ZoomRules.zoomIn(it.zoom) else ZoomRules.fit())
        }
    }

    fun pan(
        dx: Float,
        dy: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ) {
        _state.update {
            it.copy(
                zoom = ZoomRules.pan(
                    state = it.zoom,
                    dx = dx,
                    dy = dy,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight,
                ),
            )
        }
    }

    fun rotate() {
        _state.update {
            it.copy(
                rotationQuarterTurns = (it.rotationQuarterTurns + 1) % 4,
                zoom = ZoomRules.fit(),
            )
        }
    }

    fun toggleChrome() {
        _state.update { it.copy(chromeVisible = !it.chromeVisible) }
    }

    fun toggleFavorite() {
        val uri = _state.value.item?.uri ?: return
        viewModelScope.launch {
            favorites.toggle(uri)
            val favorite = favorites.isFavorite(uri)
            _state.update {
                if (it.item?.uri == uri) it.copy(isFavorite = favorite) else it
            }
        }
    }

    fun togglePlayPause() {
        val player = _currentVideoPlayer.value ?: return
        if (_state.value.item?.type != MediaType.VIDEO) return
        player.toggle()
        _state.update { it.copy(video = player.state.value) }
    }

    fun seekBy(deltaMs: Long) {
        _currentVideoPlayer.value?.seekBy(deltaMs)
    }

    /** Lifecycle pause: returning to the viewer keeps the media ready but paused. */
    fun pauseVideo() {
        val player = _currentVideoPlayer.value ?: return
        player.pause()
        _state.update { it.copy(video = player.state.value) }
    }

    /** Disposal path: no player, collector or ticker survives the viewer. */
    fun releaseVideo() {
        videoStateJob?.cancel()
        videoStateJob = null
        _currentVideoPlayer.value?.release()
        _currentVideoPlayer.value = null
        _state.update { it.copy(video = VideoPlayerState()) }
    }

    /**
     * Invalidates and cancels any in-flight load or page as well as releasing
     * the player. Route disposal calls this so a slow repository cannot attach
     * and autoplay a video after the viewer is gone.
     */
    fun dispose() {
        active = false
        externalSource = false
        generation++
        loadJob?.cancel()
        pagingJob?.cancel()
        paging = false
        slideshowController.stop()
        releaseVideo()
        loaded = emptyList()
        sequenceQuery = null
        _state.value = ViewerUiState(loading = false, count = 0)
    }

    fun toggleSlideshow() {
        if (_state.value.slideshow) {
            stopSlideshow()
            return
        }
        beginSlideshow()
    }

    /** Shared by Call and a slideshow launch flag; never starts before a photo loads. */
    private fun beginSlideshow() {
        val snapshot = _state.value
        if (externalSource || snapshot.loading || snapshot.slideshow) return
        if (snapshot.item?.type != MediaType.IMAGE) return
        _state.update { it.copy(slideshow = true, chromeVisible = false) }
        slideshowController.start(viewModelScope) { onSlideshowTick() }
    }

    /** Any non-arrow key while a show runs stops it before doing its own action. */
    fun onAnyKey() {
        if (_state.value.slideshow) stopSlideshow()
    }

    /**
     * Removes the submitted URIs and keeps the viewer on the item now occupying
     * the same index (the next item); deleting the last falls back one. An
     * empty sequence finishes with no item so the route can close.
     */
    fun submitDeleteResult(uris: List<String>) {
        if (!active) return
        val snapshot = _state.value
        if (uris.isEmpty() || snapshot.item == null) return
        val removed = uris.toSet()
        val removedLoaded = loaded.count { it.uri in removed }
        if (removedLoaded == 0) return

        val removedBefore = loaded.take(snapshot.index).count { it.uri in removed }
        loaded = loaded.filterNot { it.uri in removed }
        val newCount = (snapshot.count - removedLoaded).coerceAtLeast(0)

        if (newCount == 0) {
            stopSlideshow()
            releaseVideo()
            _state.value = ViewerUiState(loading = false, count = 0)
            return
        }

        val newIndex = (snapshot.index - removedBefore).coerceIn(0, newCount - 1)
        if (newIndex < loaded.size) {
            showAt(newIndex)
            _state.update { it.copy(count = newCount) }
        } else {
            // The deleted item was the last loaded one but more of the query
            // follows. Keep the chrome usable while the next page arrives.
            _state.update { it.copy(count = newCount, loading = true) }
            pageAfterDelete(newIndex, newCount)
        }
    }

    override fun onCleared() {
        dispose()
    }

    /** Test view of the single-flight paging guard; not part of the UI state. */
    @androidx.annotation.VisibleForTesting
    internal val isPaging: Boolean get() = paging

    /**
     * True once the current load/page actually finished cancelling. Tests use
     * this to wait for a gated repository's continuation to return to Main
     * before the test dispatcher is reset.
     */
    @androidx.annotation.VisibleForTesting
    internal val areJobsCompleted: Boolean
        get() = (loadJob?.isCompleted ?: true) && (pagingJob?.isCompleted ?: true)

    private fun move(delta: Int) {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.item == null) return
        val target = snapshot.index + delta
        if (target !in 0 until snapshot.count) return
        if (target < loaded.size) {
            showAt(target)
            return
        }
        if (delta < 0 || paging || loaded.size >= snapshot.count) return
        pageForward(target)
    }

    private fun showAt(index: Int) {
        val item = loaded.getOrNull(index) ?: return
        _state.update {
            it.copy(
                item = item,
                index = index,
                zoom = ZoomRules.fit(),
                rotationQuarterTurns = 0,
                // A video has no chrome toggle (OK and Call are playback), so
                // landing on one must never inherit a hidden photo chrome.
                chromeVisible = if (item.type == MediaType.VIDEO) true else it.chromeVisible,
            )
        }
        prepareVideo(item, autoplay = false)
        syncFavorite(item.uri)
    }

    private fun syncFavorite(uri: String?) {
        if (uri == null) return
        viewModelScope.launch {
            val favorite = favorites.isFavorite(uri)
            _state.update {
                if (it.item?.uri == uri) it.copy(isFavorite = favorite) else it
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            favorites.favorites.collect { entries ->
                val uri = _state.value.item?.uri ?: return@collect
                val favorite = entries.any { it.uri == uri }
                _state.update {
                    if (it.item?.uri == uri && it.isFavorite != favorite) {
                        it.copy(isFavorite = favorite)
                    } else {
                        it
                    }
                }
            }
        }
    }

    /**
     * An external delete (another app, or the system) must not leave the
     * current URI on screen. A delete this viewer requested is deliberately
     * skipped: its coordinator result is what advances to the next item.
     */
    private fun observeRepository() {
        viewModelScope.launch {
            repository.changes.collect {
                if (!active || externalSource) return@collect
                val uri = _state.value.item?.uri ?: return@collect
                if (deleteCoordinator.isDeletePending(uri)) return@collect
                val exists = withContext(ioDispatcher) { repository.item(uri) != null }
                if (!exists && _state.value.item?.uri == uri) {
                    stopSlideshow()
                    releaseVideo()
                    _state.value = ViewerUiState(loading = false, count = 0)
                }
            }
        }
    }

    private fun observeDeleteResults() {
        viewModelScope.launch {
            deleteCoordinator.results.collect { result ->
                if (!active) return@collect
                when (result) {
                    is DeleteResult.Deleted -> submitDeleteResult(result.uris)
                    is DeleteResult.Denied -> messageStore.show(R.string.delete_denied)
                    is DeleteResult.Failed -> messageStore.show(R.string.delete_failed)
                }
            }
        }
    }

    private fun prepareVideo(item: MediaItem?, autoplay: Boolean) {
        releaseVideo()
        if (item?.type != MediaType.VIDEO) return
        val player = videoPlayers.create(viewModelScope)
        _currentVideoPlayer.value = player
        player.setMedia(item.uri)
        _state.update { it.copy(video = player.state.value) }
        videoStateJob = viewModelScope.launch {
            player.state.collect { videoState ->
                _state.update { it.copy(video = videoState) }
            }
        }
        if (autoplay) player.play() else player.pause()
        _state.update { it.copy(video = player.state.value) }
    }

    private fun pageForward(target: Int) {
        val query = sequenceQuery ?: run {
            _state.update { it.copy(count = loaded.size) }
            return
        }
        // If the user steps back (or a slideshow tick moves on) while the page
        // is in flight, the page must not drag them forward to `target`.
        val expectedIndex = _state.value.index
        paging = true
        val requestGeneration = generation
        pagingJob = viewModelScope.launch {
            try {
                val page = withContext(ioDispatcher) {
                    repository.page(query, loaded.size, PAGE_SIZE)
                }
                if (requestGeneration != generation) return@launch
                val added = appendNewItems(page)
                if (added.isEmpty()) {
                    _state.update { it.copy(count = loaded.size) }
                    stopSlideshowAtEnd()
                    return@launch
                }
                // A show that started while this page was in flight owns
                // navigation now; do not jump onto a pre-show video target.
                if (_state.value.slideshow) return@launch
                if (_state.value.index != expectedIndex) return@launch
                showAt(target.coerceAtMost(loaded.lastIndex))
            } finally {
                // A newer start/page owns the flag now; only the generation
                // that opened this job may clear it.
                if (requestGeneration == generation) paging = false
            }
        }
    }

    private fun pageAfterDelete(target: Int, newCount: Int) {
        val query = sequenceQuery ?: run {
            _state.update { it.copy(count = newCount, loading = false) }
            return
        }
        paging = true
        val requestGeneration = generation
        pagingJob = viewModelScope.launch {
            try {
                val page = withContext(ioDispatcher) {
                    repository.page(query, loaded.size, PAGE_SIZE)
                }
                if (requestGeneration != generation) return@launch
                appendNewItems(page)
                val index = target.coerceIn(0, newCount - 1)
                if (index < loaded.size) {
                    showAt(index)
                } else if (loaded.isNotEmpty()) {
                    showAt(loaded.lastIndex)
                } else {
                    releaseVideo()
                    _state.value = ViewerUiState(loading = false, count = newCount)
                    return@launch
                }
                _state.update { it.copy(count = newCount, loading = false) }
            } finally {
                if (requestGeneration == generation) paging = false
            }
        }
    }

    /** Appends the page, skipping any URI already in the window. */
    private fun appendNewItems(page: List<MediaItem>): List<MediaItem> {
        val seen = loaded.mapTo(HashSet()) { it.uri }
        val added = page.filter { seen.add(it.uri) }
        loaded = loaded + added
        return added
    }

    private fun onSlideshowTick() {
        slideshowMove(1)
    }

    /**
     * A show only ever displays photos. Both arrow keys and ticks scan past
     * videos; forward scans page in more items until they find a photo, and
     * stop the show on the last photo when the sequence has no photo left.
     */
    private fun slideshowMove(delta: Int) {
        val snapshot = _state.value
        if (!snapshot.slideshow || snapshot.item == null) return
        val target = findPhoto(snapshot.index, delta)
        if (target != null) {
            showAt(target)
            return
        }
        if (delta < 0) return
        if (paging) return
        if (loaded.size >= snapshot.count) {
            stopSlideshow()
            return
        }
        pageForSlideshow(delta)
    }

    private fun findPhoto(fromIndex: Int, delta: Int): Int? {
        var index = fromIndex + delta
        while (index in loaded.indices) {
            if (loaded[index].type == MediaType.IMAGE) return index
            index += delta
        }
        return null
    }

    private fun pageForSlideshow(delta: Int) {
        val query = sequenceQuery ?: run {
            stopSlideshow()
            return
        }
        val expectedIndex = _state.value.index
        val requestGeneration = generation
        paging = true
        pagingJob = viewModelScope.launch {
            try {
                while (true) {
                    val page = withContext(ioDispatcher) {
                        repository.page(query, loaded.size, PAGE_SIZE)
                    }
                    if (requestGeneration != generation) return@launch
                    if (_state.value.index != expectedIndex || !_state.value.slideshow) {
                        return@launch
                    }
                    if (appendNewItems(page).isEmpty()) {
                        _state.update { it.copy(count = loaded.size) }
                        stopSlideshow()
                        return@launch
                    }
                    val target = findPhoto(expectedIndex, delta)
                    if (target != null) {
                        showAt(target)
                        return@launch
                    }
                    if (loaded.size >= _state.value.count) {
                        stopSlideshow()
                        return@launch
                    }
                }
            } finally {
                if (requestGeneration == generation) paging = false
            }
        }
    }

    fun stopSlideshow() {
        slideshowController.stop()
        _state.update {
            if (it.slideshow) it.copy(slideshow = false, chromeVisible = true) else it
        }
    }

    private fun stopSlideshowAtEnd() {
        val snapshot = _state.value
        if (snapshot.slideshow && snapshot.index >= snapshot.count - 1) stopSlideshow()
    }

    private suspend fun loadSequence(source: ViewerSource, startUri: String): LoadedSequence {
        val external = source.externalMeta()
        if (external != null) {
            val item = repository.item(startUri) ?: MediaItem(
                id = 0L,
                uri = startUri,
                type = external.type,
                name = external.displayName.ifBlank { fallbackDisplayName(startUri) },
                sizeBytes = 0L,
                width = 0,
                height = 0,
                durationMs = 0L,
                takenAtEpochSec = 0L,
                addedAtEpochSec = 0L,
                bucketId = "",
                bucketName = "",
                mimeType = external.mimeType,
            )
            return LoadedSequence(
                items = listOf(item),
                index = 0,
                count = 1,
                query = null,
            )
        }

        val query = source.query()
        if (query != null) {
            val sort = settings.sort.first()
            val filter = settings.filter.first()
            return loadPaged(query.copy(sort = sort, filter = filter), startUri)
        }

        val searchText = source.searchText()
        if (searchText != null) {
            val results = repository.search(searchText, settings.filter.first(), PAGE_SIZE)
            return LoadedSequence(
                items = results,
                index = results.indexOfFirst { it.uri == startUri },
                count = results.size,
                query = null,
            )
        }

        val items = repository.items(favorites.favorites.first().map { it.uri })
        return LoadedSequence(
            items = items,
            index = items.indexOfFirst { it.uri == startUri },
            count = items.size,
            query = null,
        )
    }

    /**
     * Pages from offset 0 until [startUri] appears, capped at [MAX_ITEMS]. The
     * loaded prefix may be longer than the page holding the start URI; that is
     * what lets right/left keep moving without a fresh query at every step.
     */
    private fun loadPaged(query: LibraryQuery, startUri: String): LoadedSequence {
        val total = repository.count(query)
        val items = ArrayList<MediaItem>(minOf(total, MAX_ITEMS))
        var index = -1
        var offset = 0
        while (offset < total && items.size < MAX_ITEMS) {
            val page = repository.page(query, offset, PAGE_SIZE)
            if (page.isEmpty()) break
            val room = MAX_ITEMS - items.size
            val accepted = if (page.size <= room) page else page.take(room)
            items += accepted
            if (startUri.isEmpty()) {
                index = 0
                break
            }
            index = items.indexOfFirst { it.uri == startUri }
            if (index >= 0 || accepted.size < page.size) break
            offset = items.size
        }
        return LoadedSequence(items = items, index = index, count = total, query = query)
    }

    private data class LoadedSequence(
        val items: List<MediaItem>,
        val index: Int,
        val count: Int,
        val query: LibraryQuery?,
    )

    private companion object {
        const val PAGE_SIZE = 200
        const val MAX_ITEMS = 10_000

        fun fallbackDisplayName(uri: String): String {
            val withoutQuery = uri.substringBefore('?').substringBefore('#')
            return withoutQuery.substringAfterLast('/').ifBlank { uri }
        }
    }
}
