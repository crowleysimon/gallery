package com.crowleysimon.gallery.ui.screens.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchUiState(
    val query: String = "",
    val results: List<MediaItem> = emptyList(),
    val searching: Boolean = false,
    val unavailable: Boolean = false,
)

/**
 * Live, bounded, contains-match search across the current library filter. The
 * query lives in [SavedStateHandle] while the screen is current; the route
 * clears it when the screen is popped so a new search starts blank.
 */
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val settings: SettingsStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var generation = 0

    init {
        val restored = savedStateHandle.get<String>(KEY_QUERY).orEmpty()
        if (restored.isNotBlank()) {
            _state.value = SearchUiState(query = restored, searching = true)
            search(restored)
        }
    }

    fun onQueryChange(text: String) {
        if (_state.value.query == text) return
        savedStateHandle[KEY_QUERY] = text
        if (text.isBlank()) {
            searchJob?.cancel()
            generation++
            _state.value = SearchUiState(query = text)
            return
        }
        // Rows from the previous query are not part of the new sequence, so
        // they must not stay openable while the new search runs.
        _state.value = SearchUiState(query = text, searching = true)
        search(text)
    }

    /** Called by the route when the screen is popped. */
    fun clear() {
        searchJob?.cancel()
        searchJob = null
        generation++
        savedStateHandle.remove<String>(KEY_QUERY)
        _state.value = SearchUiState()
    }

    fun retry() {
        if (_state.value.query.isNotBlank()) search(_state.value.query)
    }

    private fun search(text: String) {
        searchJob?.cancel()
        val requestGeneration = ++generation
        _state.value = _state.value.copy(searching = true)

        searchJob = viewModelScope.launch {
            val filter = settings.filter.first()
            val result = withContext(ioDispatcher) {
                repository.searchResult(text, filter, MAX_RESULTS)
            }
            if (requestGeneration != generation) return@launch
            when (result) {
                is MediaResult.Found -> _state.value = SearchUiState(
                    query = text, results = result.value,
                )
                else -> _state.value = SearchUiState(query = text, unavailable = true)
            }
        }
    }

    companion object {
        const val KEY_QUERY = "query"
        const val MAX_RESULTS = 200
    }
}
