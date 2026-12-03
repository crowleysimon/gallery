package com.crowleysimon.gallery.ui.screens.sortfilter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SortFilterUiState(
    val sort: SortOrder = SettingsStore.DEFAULT_SORT,
    val filter: MediaFilter = SettingsStore.DEFAULT_FILTER,
)

@HiltViewModel
class SortFilterViewModel @Inject constructor(
    private val settings: SettingsStore,
) : ViewModel() {
    private val _state = MutableStateFlow(SortFilterUiState())
    val state: StateFlow<SortFilterUiState> = _state.asStateFlow()

    // While a write is in flight, the store's first (or older) emission must
    // not snap the UI back. Only the latest requested value may land until the
    // store confirms it; then external changes are adopted again.
    private var pendingSort: SortOrder? = null
    private var pendingFilter: MediaFilter? = null

    init {
        viewModelScope.launch {
            settings.sort.collect { sort ->
                if (pendingSort == null || sort == pendingSort) {
                    _state.update { it.copy(sort = sort) }
                }
            }
        }
        viewModelScope.launch {
            settings.filter.collect { filter ->
                if (pendingFilter == null || filter == pendingFilter) {
                    _state.update { it.copy(filter = filter) }
                }
            }
        }
    }

    fun setSort(value: SortOrder) {
        _state.update { it.copy(sort = value) }
        pendingSort = value
        viewModelScope.launch {
            try {
                settings.setSort(value)
            } finally {
                if (pendingSort == value) pendingSort = null
            }
        }
    }

    fun setFilter(value: MediaFilter) {
        _state.update { it.copy(filter = value) }
        pendingFilter = value
        viewModelScope.launch {
            try {
                settings.setFilter(value)
            } finally {
                if (pendingFilter == value) pendingFilter = null
            }
        }
    }

    /** Left/Right pass -1/+1; OK uses the forward cycle. */
    fun adjustSort(delta: Int) {
        val current = _state.value.sort
        setSort(if (delta < 0) current.previous() else current.next())
    }

    fun adjustFilter(delta: Int) {
        val current = _state.value.filter
        setFilter(if (delta < 0) current.previous() else current.next())
    }
}
