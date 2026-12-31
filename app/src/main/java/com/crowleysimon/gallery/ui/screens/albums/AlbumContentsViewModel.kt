package com.crowleysimon.gallery.ui.screens.albums

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.DateGroups
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumContentsUiState(
    val groups: List<GalleryGroup> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val unavailable: Boolean = false,
    val focusUri: String? = null,
    val columns: Int = SettingsStore.DEFAULT_GRID_COLUMNS,
    val favoriteUris: Set<String> = emptySet(),
    val title: String = "",
)

/**
 * One album's grid: the Photos query narrowed by [bucketId]. It pages in
 * 200-item windows, follows sort/filter/grid-column settings, refreshes in
 * place on library changes and deletes, and keeps favorite stars live.
 */
@HiltViewModel
class AlbumContentsViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val favorites: FavoritesRepository,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val accessStore: AccessStateStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val deleteCoordinator: DeleteCoordinator,
    private val messageStore: MessageStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(AlbumContentsUiState())
    val state: StateFlow<AlbumContentsUiState> = _state.asStateFlow()

    private val loadDispatcher = ioDispatcher.limitedParallelism(1)
    private val generation = AtomicInteger(0)

    @Volatile
    private var refreshing = false
    @Volatile
    private var bucketId: String? = null
    private var enteredAccess: AccessState? = null
    private val bucketTitles = ConcurrentHashMap<String, String>()
    private var query = LibraryQuery()
    private var loaded: List<MediaItem> = emptyList()
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var nextCursor: MediaItem? = null
    private var reachedEnd = false
    private var restoredFocusUri: String? = null
    private var restoredLoadedCount: Int = 0

    init {
        observeSettings()
        observeGridColumns()
        observeFavorites()
        observeAccess()
        observeRepository()
        observeDeleteResults()
    }

    fun start(bucketId: String, bucketName: String? = null) {
        if (bucketName != null) bucketTitles[bucketId] = bucketName
        val access = accessStore.state.value
        val knownTitle = bucketTitles[bucketId]

        if (this.bucketId == bucketId) {
            // The Activity-scoped VM survives leaving the album. Re-entering
            // the same bucket under a different grant must re-resolve it.
            if (knownTitle != null) {
                _state.update { if (it.title == knownTitle) it else it.copy(title = knownTitle) }
            }
            if (enteredAccess != access) {
                enteredAccess = access
                refresh()
            }
            return
        }

        this.bucketId = bucketId
        enteredAccess = access
        nextCursor = null
        reachedEnd = false
        loaded = emptyList()
        query = query.copy(bucketId = bucketId)
        restoredFocusUri = savedStateHandle[focusKey(bucketId)]
        restoredLoadedCount = savedStateHandle[loadedKey(bucketId)] ?: 0
        _state.value = AlbumContentsUiState(
            loading = true,
            columns = _state.value.columns,
            favoriteUris = _state.value.favoriteUris,
            title = knownTitle ?: bucketId,
        )
        refresh()
    }

    fun refresh() {
        val bucket = bucketId ?: return
        val requestGeneration = generation.incrementAndGet()
        refreshing = true
        loadJob?.cancel()
        loadMoreJob?.cancel()
        _state.update {
            it.copy(
                loading = it.groups.isEmpty(),
                loadingMore = false,
            )
        }

        val windowSize = maxOf(
            PAGE_SIZE,
            _state.value.groups.sumOf { it.items.size },
            restoredLoadedCount,
        )
        val request = query.copy(bucketId = bucket)

        loadJob = viewModelScope.launch(loadDispatcher) {
            val previousFocus = _state.value.focusUri ?: restoredFocusUri
            val previousIndex = loaded.indexOfFirst { it.uri == previousFocus }
                .takeIf { it >= 0 } ?: 0

            val total = repository.countResult(request)
            if (total !is MediaResult.Found) {
                publishMediaFailure(requestGeneration)
                return@launch
            }
            val page = repository.pageAfter(request, null, windowSize)
            if (page !is MediaResult.Found) {
                publishMediaFailure(requestGeneration)
                return@launch
            }
            if (requestGeneration != generation.get()) return@launch

            loaded = page.value
            nextCursor = page.value.lastOrNull()
            reachedEnd = page.value.isEmpty() || page.value.size >= total.value
            page.value.firstOrNull()?.let { bucketTitles[bucket] = it.bucketName }
            val focus = focusAfterLoad(page.value, previousFocus, previousIndex)
            restoredFocusUri = null
            restoredLoadedCount = 0
            savedStateHandle[loadedKey(bucket)] = loaded.size
            if (focus != null) savedStateHandle[focusKey(bucket)] = focus
            _state.update {
                it.copy(
                    groups = DateGroups.group(page.value, request.sort, clock),
                    total = total.value,
                    loading = false,
                    loadingMore = false,
                    unavailable = false,
                    focusUri = focus,
                    title = bucketTitles[bucket] ?: bucket,
                )
            }
            refreshing = false
        }
    }

    fun loadMore() {
        val bucket = bucketId ?: return
        val snapshot = _state.value
        if (refreshing || snapshot.loading || snapshot.loadingMore || reachedEnd) return
        val offset = snapshot.groups.sumOf { it.items.size }
        if (offset == 0) return
        val cursor = nextCursor ?: return

        val requestGeneration = generation.get()
        val request = query.copy(bucketId = bucket)
        _state.update { it.copy(loadingMore = true) }
        loadMoreJob = viewModelScope.launch(loadDispatcher) {
            val next = repository.pageAfter(request, cursor, PAGE_SIZE)
            if (requestGeneration != generation.get() || loaded.size != offset || next !is MediaResult.Found) {
                if (requestGeneration == generation.get()) {
                    publishMediaFailure(requestGeneration)
                }
                return@launch
            }
            if (next.value.isEmpty()) {
                reachedEnd = true
                _state.update { it.copy(total = loaded.size, loadingMore = false) }
                return@launch
            }

            val merged = (loaded + next.value).distinctBy { it.uri }
            nextCursor = next.value.lastOrNull() ?: nextCursor
            reachedEnd = next.value.size < PAGE_SIZE
            loaded = merged
            savedStateHandle[loadedKey(bucket)] = loaded.size
            _state.update {
                it.copy(
                    groups = DateGroups.group(merged, request.sort, clock),
                    loadingMore = false,
                )
            }
        }
    }

    private fun publishMediaFailure(requestGeneration: Int) {
        if (requestGeneration != generation.get()) return
        refreshing = false
        _state.update { it.copy(loading = false, loadingMore = false, unavailable = true) }
    }

    fun focus(uri: String) {
        val bucket = bucketId ?: return
        savedStateHandle[focusKey(bucket)] = uri
        if (_state.value.focusUri == uri) return
        _state.update { it.copy(focusUri = uri) }
    }

    private fun focusAfterLoad(
        items: List<MediaItem>,
        oldFocus: String?,
        oldIndex: Int,
    ): String? {
        if (items.isEmpty()) return null
        if (oldFocus != null && items.any { it.uri == oldFocus }) return oldFocus
        return items.getOrNull(oldIndex.coerceIn(0, items.lastIndex))?.uri ?: items.first().uri
    }

    private fun observeSettings() {
        viewModelScope.launch(ioDispatcher) {
            combine(settings.sort, settings.filter) { sort, filter -> sort to filter }
                .distinctUntilChanged()
                .collect { (sort, filter) ->
                    val next = query.copy(sort = sort, filter = filter)
                    if (next != query) {
                        query = next
                        if (bucketId != null) refresh()
                    }
                }
        }
    }

    private fun observeGridColumns() {
        viewModelScope.launch(ioDispatcher) {
            settings.gridColumns.distinctUntilChanged().collect { columns ->
                _state.update { if (it.columns == columns) it else it.copy(columns = columns) }
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            favorites.favorites.collect { entries ->
                val uris = entries.mapTo(HashSet()) { it.uri }
                _state.update {
                    if (it.favoriteUris == uris) it else it.copy(favoriteUris = uris)
                }
            }
        }
    }

    private fun observeAccess() {
        var previous: AccessState? = null
        viewModelScope.launch(ioDispatcher) {
            accessStore.state.collect { access ->
                val visible = access == AccessState.Partial || access == AccessState.Full
                // Re-resolve when a real visible grant transition happens
                // (including Denied -> Full after Select more).
                if (visible && previous != null && previous != access && bucketId != null) {
                    refresh()
                }
                previous = access
            }
        }
    }

    private fun observeRepository() {
        viewModelScope.launch(ioDispatcher) {
            repository.changes.collect {
                if (bucketId != null) refresh()
            }
        }
    }

    private fun observeDeleteResults() {
        viewModelScope.launch {
            deleteCoordinator.results.collect { result ->
                if (bucketId == null) return@collect
                when (result) {
                    is DeleteResult.Deleted -> refresh()
                    is DeleteResult.Denied -> messageStore.show(R.string.delete_denied)
                    is DeleteResult.Failed -> messageStore.show(R.string.delete_failed)
                }
            }
        }
    }

    private fun focusKey(bucketId: String) = "albumFocus:$bucketId"

    private fun loadedKey(bucketId: String) = "albumLoaded:$bucketId"

    private companion object {
        const val PAGE_SIZE = 200
    }
}
