package com.crowleysimon.gallery.ui.screens.photos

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
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.DateGroups
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotosUiState(
    val groups: List<GalleryGroup> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val unavailable: Boolean = false,
    val focusUri: String? = null,
    val partialAccess: Boolean = false,
    val columns: Int = SettingsStore.DEFAULT_GRID_COLUMNS,
    val selectionMode: Boolean = false,
    val selectedUris: List<String> = emptyList(),
    val favoriteUris: Set<String> = emptySet(),
)

/**
 * Loads the first page immediately, then appends 200-item windows as the grid
 * approaches its end. Repository work runs on [ioDispatcher]; every load is
 * tagged with a generation so a slow page from an old query or an old library
 * change cannot overwrite the current one.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PhotosViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val settings: SettingsStore,
    private val accessStore: AccessStateStore,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val deleteCoordinator: DeleteCoordinator,
    private val messageStore: MessageStore,
    private val selectionController: SelectionController,
    private val favorites: FavoritesRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(PhotosUiState())
    val state: StateFlow<PhotosUiState> = _state.asStateFlow()

    /**
     * Repository calls are blocking, so loads share one lane. That keeps the
     * `loaded` window ordered even when a refresh cancels a paging job that is
     * already inside a query.
     */
    private val loadDispatcher = ioDispatcher.limitedParallelism(1)

    private var query = LibraryQuery()
    private var loaded: List<MediaItem> = emptyList()
    private val generation = AtomicInteger(0)

    /** Set synchronously by [refresh] and cleared only by the winning load. */
    @Volatile
    private var refreshing = false

    private var restoredFocusUri: String? = savedStateHandle[KEY_FOCUS_URI]
    private var restoredLoadedCount: Int = savedStateHandle[KEY_LOADED_COUNT] ?: 0
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var nextCursor: MediaItem? = null
    private var reachedEnd = false

    init {
        observeSettings()
        observeAccess()
        observeRepository()
        observeSelection()
        observeDeleteResults()
        observeFavorites()
        refresh()
    }

    fun refresh() {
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

        // Reload the whole window the user already has, so focus beyond the
        // first page survives a change or a delete. Captured before launching.
        val windowSize = maxOf(
            PAGE_SIZE,
            _state.value.groups.sumOf { it.items.size },
            restoredLoadedCount,
        )

        loadJob = viewModelScope.launch(loadDispatcher) {
            val request = query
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
            val focus = focusAfterLoad(page.value, previousFocus, previousIndex)
            restoredFocusUri = null
            restoredLoadedCount = 0
            savedStateHandle[KEY_LOADED_COUNT] = loaded.size
            if (focus != null) savedStateHandle[KEY_FOCUS_URI] = focus
            _state.update {
                val valid = page.value.mapTo(HashSet()) { item -> item.uri }
                val pruned = it.selectedUris.filter { uri -> uri in valid }
                val exitSelection = it.selectionMode &&
                    it.selectedUris.isNotEmpty() &&
                    pruned.isEmpty()
                it.copy(
                    groups = DateGroups.group(page.value, request.sort, clock),
                    total = total.value,
                    loading = false,
                    loadingMore = false,
                    unavailable = false,
                    focusUri = focus,
                    selectionMode = if (exitSelection) false else it.selectionMode,
                    selectedUris = pruned,
                )
            }
            refreshing = false
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (refreshing || snapshot.loading || snapshot.loadingMore || reachedEnd) return
        val offset = snapshot.groups.sumOf { it.items.size }
        if (offset == 0) return
        val cursor = nextCursor ?: return

        val requestGeneration = generation.get()
        val request = query
        _state.update { it.copy(loadingMore = true) }
        loadMoreJob = viewModelScope.launch(loadDispatcher) {
            val next = repository.pageAfter(request, cursor, PAGE_SIZE)
            if (requestGeneration != generation.get() || loaded.size != offset || next !is MediaResult.Found) {
                // A refresh owns the window now; only clear the append flag
                // when no newer generation has taken over.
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
            savedStateHandle[KEY_LOADED_COUNT] = loaded.size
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
        _state.update {
            it.copy(loading = false, loadingMore = false, unavailable = true)
        }
    }

    fun focus(uri: String) {
        savedStateHandle[KEY_FOCUS_URI] = uri
        if (_state.value.focusUri == uri) return
        _state.update { it.copy(focusUri = uri) }
    }

    fun enterSelection(uri: String) {
        savedStateHandle[KEY_FOCUS_URI] = uri
        _state.update {
            it.copy(
                focusUri = uri,
                selectionMode = true,
                selectedUris = listOf(uri),
            )
        }
    }

    fun toggleSelection(uri: String) {
        _state.update { state ->
            if (!state.selectionMode) {
                state.copy(selectionMode = true, selectedUris = listOf(uri))
            } else {
                state.copy(
                    selectedUris = if (uri in state.selectedUris) {
                        state.selectedUris - uri
                    } else {
                        state.selectedUris + uri
                    },
                )
            }
        }
    }

    fun selectAll() {
        val selected = _state.value.groups.flatMap { group -> group.items.map { it.uri } }
        _state.update { it.copy(selectionMode = true, selectedUris = selected) }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedUris = emptyList()) }
    }

    fun exitSelection() {
        _state.update { it.copy(selectionMode = false, selectedUris = emptyList()) }
    }

    /** Refresh in place after a delete consent dialog, keeping the nearest item. */
    fun submitDeleteResult(uris: List<String>) {
        if (uris.isEmpty()) return
        val removed = uris.toSet()
        _state.update { state ->
            val remaining = state.selectedUris.filterNot { it in removed }
            val exitSelection = state.selectionMode &&
                state.selectedUris.isNotEmpty() &&
                remaining.isEmpty()
            state.copy(
                selectionMode = if (exitSelection) false else state.selectionMode,
                selectedUris = remaining,
            )
        }
        refresh()
    }

    private fun observeSettings() {
        viewModelScope.launch(ioDispatcher) {
            combine(settings.sort, settings.filter) { sort, filter ->
                LibraryQuery(sort = sort, filter = filter)
            }
                .distinctUntilChanged()
                .collect { next ->
                    if (next != query) {
                        query = next
                        refresh()
                    }
                }
        }
        viewModelScope.launch(ioDispatcher) {
            settings.gridColumns.distinctUntilChanged().collect { columns ->
                _state.update { if (it.columns == columns) it else it.copy(columns = columns) }
            }
        }
    }

    private fun observeAccess() {
        var previous: AccessState? = null
        viewModelScope.launch(ioDispatcher) {
            accessStore.state.collect { access ->
                val partial = access == AccessState.Partial
                _state.update {
                    if (it.partialAccess == partial) it else it.copy(partialAccess = partial)
                }

                // A re-selection can change visible MediaStore rows without a
                // content change, so any move into a visible state from a
                // different non-null state reloads. That includes
                // Denied -> Partial/Full: the retained Activity-scoped VM must
                // not keep a stale Full window or a wrong partial banner.
                val isVisible = access == AccessState.Partial || access == AccessState.Full
                if (isVisible && previous != null && previous != access) {
                    refresh()
                }
                previous = access
            }
        }
    }

    private fun observeRepository() {
        viewModelScope.launch(ioDispatcher) {
            repository.changes.collect { refresh() }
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

    private fun observeSelection() {
        viewModelScope.launch {
            selectionController.pending.collect { uri ->
                if (uri != null) {
                    enterSelection(uri)
                    selectionController.consume(uri)
                }
            }
        }
    }

    private fun observeDeleteResults() {
        viewModelScope.launch {
            deleteCoordinator.results.collect { result ->
                when (result) {
                    is DeleteResult.Deleted -> submitDeleteResult(result.uris)
                    is DeleteResult.Denied -> messageStore.show(R.string.delete_denied)
                    is DeleteResult.Failed -> messageStore.show(R.string.delete_failed)
                }
            }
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

    private companion object {
        const val PAGE_SIZE = 200
        const val KEY_FOCUS_URI = "focusUri"
        const val KEY_LOADED_COUNT = "loadedCount"
    }
}
