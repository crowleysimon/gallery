package com.crowleysimon.gallery.ui.screens.favorites

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.FavoriteEntity
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaItems
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.DateGroups
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FavoritesUiState(
    val groups: List<GalleryGroup> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val unavailable: Boolean = false,
    val partialAccess: Boolean = false,
    val columns: Int = SettingsStore.DEFAULT_GRID_COLUMNS,
    val favoriteUris: Set<String> = emptySet(),
    val focusUri: String? = null,
)

/**
 * The Favorites root. Room owns the order (`addedAt` descending); the resolved
 * MediaStore items keep that order and are grouped by the date each one was
 * favorited. Dangling favorites are pruned lazily, and only under full media
 * access: under partial access a missing URI may simply be unselected.
 */
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val favorites: FavoritesRepository,
    private val repository: MediaRepository,
    private val settings: SettingsStore,
    private val clock: Clock,
    private val accessStore: AccessStateStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val deleteCoordinator: DeleteCoordinator,
    private val messageStore: MessageStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(FavoritesUiState())
    val state: StateFlow<FavoritesUiState> = _state.asStateFlow()

    private val generation = AtomicInteger(0)

    /** Set by the access collector; Volatile so an IO load sees the latest grant. */
    @Volatile
    private var currentAccess: AccessState = AccessState.NotRequested
    @Volatile
    private var currentFavorites: List<FavoriteEntity> = emptyList()
    private var loadJob: Job? = null
    private var pendingWindow: List<FavoriteEntity> = emptyList()
    private var pendingAccess: AccessState? = null
    private var pendingMediaRevision = -1L
    private var mediaRevision = 0L
    private var loadedEntries: List<FavoriteEntity> = emptyList()
    private val mediaCache = mutableMapOf<String, MediaItem>()
    private var restoredFocusUri: String? = savedStateHandle[KEY_FOCUS_URI]

    init {
        // Capture an already-known grant before Favorites can request its first
        // window; the access observer still handles subsequent grant changes.
        observeAccess()
        observeFavorites()
        observeRepository()
        observeGridColumns()
        observeDeleteResults()
    }

    fun refresh() {
        val windowSize = maxOf(PAGE_SIZE, loadedEntries.size)
        val pageEntries = currentFavorites.take(windowSize)
        // Initial Favorites/access emissions can request the same window. Coalesce
        // in-flight and completed windows, but never a provider/cache invalidation.
        if (
            !_state.value.unavailable &&
            (loadJob?.isActive == true || loadedEntries == pageEntries) &&
            pendingAccess == currentAccess && pendingWindow == pageEntries &&
            pendingMediaRevision == mediaRevision
        ) return
        val requestGeneration = generation.incrementAndGet()
        pendingWindow = pageEntries
        pendingAccess = currentAccess
        pendingMediaRevision = mediaRevision
        _state.update { it.copy(loading = it.groups.isEmpty(), loadingMore = false) }
        loadJob?.cancel()

        loadJob = viewModelScope.launch {
            val access = currentAccess
            val result = resolve(pageEntries)
            when (result) {
                is MediaResult.Found -> {
                    // A newer generation must never apply, cache or prune an
                    // old snapshot, even when its provider query cannot be cancelled.
                    if (requestGeneration != generation.get()) return@launch
                    mediaCache.putAll(result.value.items.associateBy { it.uri })
                    var effectiveEntries = pageEntries
                    val batch = result.value
                    if (access == AccessState.Full && currentAccess == AccessState.Full &&
                        batch.confirmedMissing.isNotEmpty()
                    ) {
                        // Only the exact URIs positively confirmed absent may be deleted.
                        val latest = favorites.favorites.first().mapTo(HashSet()) { it.uri }
                        val toRemove = batch.confirmedMissing.filter { it in latest }
                        if (toRemove.isNotEmpty()) {
                            favorites.remove(toRemove)
                            effectiveEntries = pageEntries.filterNot { it.uri in toRemove }
                        }
                        if (requestGeneration != generation.get()) return@launch
                    }
                    loadedEntries = effectiveEntries
                    val items = effectiveEntries.mapNotNull { entry -> mediaCache[entry.uri] }
                    apply(effectiveEntries, items)
                }
                else -> {
                    if (requestGeneration == generation.get()) {
                        _state.update {
                            it.copy(loading = false, loadingMore = false, unavailable = true)
                        }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.loadingMore || loadJob?.isActive == true) return
        val entries = currentFavorites
        if (loadedEntries.isEmpty() || loadedEntries.size >= entries.size) return
        val previousCount = loadedEntries.size
        val page = entries.drop(previousCount).take(PAGE_SIZE)
        val requestGeneration = generation.get()
        _state.update { it.copy(loadingMore = true) }
        loadJob = viewModelScope.launch {
            val result = resolve(page)
            if (requestGeneration != generation.get()) return@launch
            if (result !is MediaResult.Found) {
                _state.update { it.copy(loadingMore = false, unavailable = true) }
                return@launch
            }
            mediaCache.putAll(result.value.items.associateBy { it.uri })
            val combined = (loadedEntries + page).distinctBy { it.uri }
            loadedEntries = combined
            apply(combined, combined.mapNotNull { mediaCache[it.uri] })
        }
    }

    private suspend fun resolve(entries: List<FavoriteEntity>): MediaResult<MediaItems> {
        // The only owner of the mutable cache is Main. A cancelled, stale IO
        // result can therefore never overwrite a newer invalidated snapshot.
        val cached = mediaCache.toMap()
        val unresolved = entries.map { it.uri }.filterNot(cached::containsKey)
        if (unresolved.isEmpty()) {
            return MediaResult.Found(MediaItems(entries.mapNotNull { cached[it.uri] }))
        }
        return when (val result = withContext(ioDispatcher) {
            repository.itemsResult(unresolved)
        }) {
            is MediaResult.Found -> {
                val resolved = cached + result.value.items.associateBy { it.uri }
                MediaResult.Found(
                    MediaItems(
                        items = entries.mapNotNull { resolved[it.uri] },
                        confirmedMissing = result.value.confirmedMissing,
                    ),
                )
            }
            else -> result
        }
    }

    private fun invalidateMediaCache() {
        mediaCache.clear()
    }

    fun focus(uri: String) {
        savedStateHandle[KEY_FOCUS_URI] = uri
        if (_state.value.focusUri == uri) return
        _state.update { it.copy(focusUri = uri) }
    }

    private fun apply(entries: List<FavoriteEntity>, items: List<MediaItem>) {
        val addedAt = entries.associate { it.uri to it.addedAtEpochSec }
        val groups = DateGroups.groupInOrder(items, clock) { item ->
            addedAt[item.uri] ?: item.addedAtEpochSec
        }

        val previousFocus = _state.value.focusUri ?: restoredFocusUri
        val previousItems = _state.value.groups.flatMap { it.items }
        val previousIndex = previousItems.indexOfFirst { it.uri == previousFocus }
            .takeIf { it >= 0 } ?: 0
        val focus = focusAfterLoad(items, previousFocus, previousIndex)

        restoredFocusUri = null
        if (focus != null) savedStateHandle[KEY_FOCUS_URI] = focus
        _state.update {
            it.copy(
                groups = groups,
                total = items.size,
                loading = false,
                partialAccess = currentAccess == AccessState.Partial,
                loadingMore = false,
                unavailable = false,
                favoriteUris = entries.mapTo(HashSet()) { entry -> entry.uri },
                focusUri = focus,
            )
        }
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

    private fun observeFavorites() {
        viewModelScope.launch {
            favorites.favorites.collect { entries ->
                currentFavorites = entries
                refresh()
            }
        }
    }

    private fun observeAccess() {
        var previous: AccessState? = null
        viewModelScope.launch {
            accessStore.state.collect { access ->
                currentAccess = access
                _state.update {
                    val partial = access == AccessState.Partial
                    if (it.partialAccess == partial) it else it.copy(partialAccess = partial)
                }

                val isVisible = access == AccessState.Partial || access == AccessState.Full
                // Any transition into a visible state must resolve: this
                // includes the first grant and Denied -> Full, not only moves
                // between Partial and Full.
                if (isVisible && previous != access) {
                    invalidateMediaCache()
                    refresh()
                }
                previous = access
            }
        }
    }

    private fun observeRepository() {
        viewModelScope.launch {
            repository.changes.collect {
                mediaRevision++
                invalidateMediaCache()
                refresh()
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

    private fun observeDeleteResults() {
        viewModelScope.launch {
            deleteCoordinator.results.collect { result ->
                when (result) {
                    is DeleteResult.Deleted -> {
                        // Consent is proof for these exact URIs, so a targeted
                        // removal is safe even when this was the last favorite
                        // (a whole-batch lookup of zero rows is unverifiable).
                        favorites.remove(result.uris)
                        refresh()
                    }

                    is DeleteResult.Denied -> messageStore.show(R.string.delete_denied)
                    is DeleteResult.Failed -> messageStore.show(R.string.delete_failed)
                }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 200
        const val KEY_FOCUS_URI = "favoritesFocusUri"
    }
}
