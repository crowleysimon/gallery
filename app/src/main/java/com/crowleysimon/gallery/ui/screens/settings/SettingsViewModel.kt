package com.crowleysimon.gallery.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val gridColumns: Int = SettingsStore.DEFAULT_GRID_COLUMNS,
    val slideshowSeconds: Int = SettingsStore.DEFAULT_SLIDESHOW_SECONDS,
    val sort: SortOrder = SettingsStore.DEFAULT_SORT,
    val filter: MediaFilter = SettingsStore.DEFAULT_FILTER,
    val hintBarStyle: HintBarStyle = SettingsStore.DEFAULT_HINT_BAR_STYLE,
    val access: AccessState = AccessState.NotRequested,
    val canFollowFamily: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val accessStore: AccessStateStore,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState(access = accessStore.state.value))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var pendingGridColumns: Int? = null
    private var pendingSlideshowSeconds: Int? = null
    private var pendingSort: SortOrder? = null
    private var pendingFilter: MediaFilter? = null
    private var pendingHintBarStyle: HintBarStyle? = null

    init {
        observe(settings.gridColumns, { pendingGridColumns }) { value ->
            _state.update { it.copy(gridColumns = value) }
        }
        observe(settings.slideshowSeconds, { pendingSlideshowSeconds }) { value ->
            _state.update { it.copy(slideshowSeconds = value) }
        }
        observe(settings.sort, { pendingSort }) { value ->
            _state.update { it.copy(sort = value) }
        }
        observe(settings.filter, { pendingFilter }) { value ->
            _state.update { it.copy(filter = value) }
        }
        observe(settings.hintBarStyle, { pendingHintBarStyle }) { value ->
            _state.update { it.copy(hintBarStyle = value) }
        }
        viewModelScope.launch {
            accessStore.state.collect { access ->
                _state.update { it.copy(access = access) }
            }
        }
        viewModelScope.launch {
            combine(
                settings.isFamilyPreferencesAvailable,
                settings.hasAppearanceOverride,
            ) { available, hasOverride -> available && hasOverride }
                .collect { canFollow ->
                    _state.update { it.copy(canFollowFamily = canFollow) }
                }
        }
    }

    fun setGridColumns(value: Int) {
        _state.update { it.copy(gridColumns = value) }
        pendingGridColumns = value
        viewModelScope.launch {
            try {
                settings.setGridColumns(value)
            } finally {
                if (pendingGridColumns == value) pendingGridColumns = null
            }
        }
    }

    fun setSlideshowSeconds(value: Int) {
        _state.update { it.copy(slideshowSeconds = value) }
        pendingSlideshowSeconds = value
        viewModelScope.launch {
            try {
                settings.setSlideshowSeconds(value)
            } finally {
                if (pendingSlideshowSeconds == value) pendingSlideshowSeconds = null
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

    fun setHintBarStyle(value: HintBarStyle) {
        _state.update { it.copy(hintBarStyle = value) }
        pendingHintBarStyle = value
        viewModelScope.launch {
            try {
                settings.setHintBarStyle(value)
            } finally {
                if (pendingHintBarStyle == value) pendingHintBarStyle = null
            }
        }
    }

    fun adjustGridColumns(delta: Int) {
        setGridColumns(nextValue(GRID_COLUMN_OPTIONS, _state.value.gridColumns, delta))
    }

    fun adjustSlideshowSeconds(delta: Int) {
        setSlideshowSeconds(
            nextValue(SLIDESHOW_OPTIONS, _state.value.slideshowSeconds, delta),
        )
    }

    fun adjustSort(delta: Int) {
        val current = _state.value.sort
        setSort(if (delta < 0) current.previous() else current.next())
    }

    fun adjustFilter(delta: Int) {
        val current = _state.value.filter
        setFilter(if (delta < 0) current.previous() else current.next())
    }

    fun adjustHintBarStyle(delta: Int) {
        val current = _state.value.hintBarStyle
        setHintBarStyle(if (delta < 0) current.previous() else current.next())
    }

    fun clearAppearanceOverrides() {
        pendingHintBarStyle = null
        viewModelScope.launch {
            settings.clearAppearanceOverrides()
        }
    }

    private fun <T> observe(
        flow: Flow<T>,
        pending: () -> T?,
        apply: (T) -> Unit,
    ) {
        viewModelScope.launch {
            flow.collect { value ->
                // The store's initial (or older) value must not snap the UI
                // back while a write is still in flight.
                val requested = pending()
                if (requested == null || value == requested) apply(value)
            }
        }
    }

    private fun nextValue(options: List<Int>, current: Int, delta: Int): Int {
        val index = options.indexOf(current).let { if (it >= 0) it else 0 }
        val target = Math.floorMod(index + delta, options.size)
        return options[target]
    }

    private companion object {
        val GRID_COLUMN_OPTIONS = listOf(2, 3)
        val SLIDESHOW_OPTIONS = listOf(3, 5, 10)
    }
}
