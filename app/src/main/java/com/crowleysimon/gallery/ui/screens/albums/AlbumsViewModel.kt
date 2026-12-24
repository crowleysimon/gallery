package com.crowleysimon.gallery.ui.screens.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.MediaFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumsUiState(
    val buckets: List<Bucket> = emptyList(),
    val loading: Boolean = true,
    val partialAccess: Boolean = false,
    val unavailable: Boolean = false,
)

/**
 * The Albums root's bucket list. MediaStore is the only source: the list is
 * reloaded when the media filter changes or the library changes, and it is
 * always sorted by most recent activity. Empty buckets are never rendered.
 */
@HiltViewModel
class AlbumsViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val settings: SettingsStore,
    private val accessStore: AccessStateStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow(AlbumsUiState())
    val state: StateFlow<AlbumsUiState> = _state.asStateFlow()

    private val loadDispatcher = ioDispatcher.limitedParallelism(1)
    private val generation = AtomicInteger(0)
    private var filter = SettingsStore.DEFAULT_FILTER

    init {
        observeFilter()
        observeAccess()
        observeRepository()
    }

    fun refresh() {
        val requestGeneration = generation.incrementAndGet()
        val requestFilter = filter
        _state.update { it.copy(loading = it.buckets.isEmpty()) }

        viewModelScope.launch(loadDispatcher) {
            val result = repository.bucketsResult(requestFilter)
            if (requestGeneration != generation.get()) return@launch
            if (result !is MediaResult.Found) {
                _state.update { it.copy(loading = false, unavailable = true) }
                return@launch
            }
            val visible = result.value
                .filter { it.count > 0 }
                .sortedWith(
                    compareByDescending<Bucket> { it.latestAtEpochSec }
                        .thenBy { it.name.lowercase() }
                        .thenBy { it.id },
                )
            _state.update { it.copy(buckets = visible, loading = false, unavailable = false) }
        }
    }

    private fun observeFilter() {
        viewModelScope.launch(ioDispatcher) {
            settings.filter.distinctUntilChanged().collect { next ->
                filter = next
                refresh()
            }
        }
    }

    private fun observeAccess() {
        var previous: AccessState? = null
        viewModelScope.launch(ioDispatcher) {
            accessStore.state.collect { access ->
                _state.update {
                    val partial = access == AccessState.Partial
                    if (it.partialAccess == partial) it else it.copy(partialAccess = partial)
                }

                val isVisible = access == AccessState.Partial || access == AccessState.Full
                // Any transition into a visible state reloads, including the
                // first grant and Denied -> Full.
                if (isVisible && previous != access) {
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
}
