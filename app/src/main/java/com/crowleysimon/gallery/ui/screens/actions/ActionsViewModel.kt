package com.crowleysimon.gallery.ui.screens.actions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaItems
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActionsUiState(
    val items: List<MediaItem> = emptyList(),
    val favorite: Boolean = false,
    val loading: Boolean = true,
    /**
     * How many URIs the menu was opened with. Zero means the empty-library
     * menu (global entries only); a positive count with no resolved items is a
     * vanished item and keeps the honest unavailable message.
     */
    val requestedCount: Int = 0,
)

@HiltViewModel
class ActionsViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val favorites: FavoritesRepository,
    private val selectionController: SelectionController,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow(ActionsUiState())
    val state: StateFlow<ActionsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0

    fun start(uris: List<String>) {
        val requestGeneration = ++generation
        loadJob?.cancel()
        _state.value = ActionsUiState(loading = true, requestedCount = uris.size)

        loadJob = viewModelScope.launch {
            when (val result = withContext(ioDispatcher) { repository.itemsResult(uris) }) {
                is MediaResult.Found -> {
                    val items = result.value.items
                    val favorite = items.singleOrNull()?.let { favorites.isFavorite(it.uri) } ?: false
                    if (requestGeneration != generation) return@launch
                    _state.value = ActionsUiState(
                        items = items,
                        favorite = favorite,
                        loading = false,
                        requestedCount = uris.size,
                    )
                }
                else -> if (requestGeneration == generation) {
                    // Unavailable and confirmed absent both leave actionable
                    // media buttons out; neither resolves a missing URI.
                    _state.value = ActionsUiState(loading = false, requestedCount = uris.size)
                }
            }
        }
    }

    fun toggleFavorite() {
        val item = _state.value.items.singleOrNull() ?: return
        viewModelScope.launch {
            favorites.toggle(item.uri)
            val favorite = favorites.isFavorite(item.uri)
            _state.update {
                if (it.items.singleOrNull()?.uri == item.uri) {
                    it.copy(favorite = favorite)
                } else {
                    it
                }
            }
        }
    }

    fun select(uri: String) {
        selectionController.requestSelect(uri)
    }
}
