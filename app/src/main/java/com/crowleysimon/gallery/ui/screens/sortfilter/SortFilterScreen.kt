package com.crowleysimon.gallery.ui.screens.sortfilter

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader

data class SortFilterCallbacks(
    val onAdjustSort: (Int) -> Unit,
    val onAdjustFilter: (Int) -> Unit,
    val onClose: () -> Unit,
)

private enum class SortFilterRow { SORT, FILTER }

@Composable
fun SortFilterScreen(
    state: SortFilterUiState,
    callbacks: SortFilterCallbacks,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = callbacks.onClose)
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val rows = SortFilterRow.entries
    val selectedRow = rows[selected.coerceIn(0, rows.lastIndex)]

    fun adjust(row: SortFilterRow, delta: Int) {
        when (row) {
            SortFilterRow.SORT -> callbacks.onAdjustSort(delta)
            SortFilterRow.FILTER -> callbacks.onAdjustFilter(delta)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_sort_filter))
        DpadList(
            items = rows,
            keyOf = { it.name },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = { row -> adjust(row, 1) },
            onHorizontal = { direction ->
                adjust(selectedRow, direction)
                true
            },
            modifier = Modifier
                .weight(1f)
                .testTag("sort-filter-list"),
            row = { row, focused ->
                FocusableRow(
                    focused = focused,
                    onClick = { adjust(row, 1) },
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(
                                when (row) {
                                    SortFilterRow.SORT -> R.string.settings_sort
                                    SortFilterRow.FILTER -> R.string.settings_filter
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(
                                when (row) {
                                    SortFilterRow.SORT -> state.sort.label()
                                    SortFilterRow.FILTER -> state.filter.label()
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        )
        HintBar(
            hints = listOf(
                Hint(
                    key = "◀▶",
                    label = stringResource(R.string.hint_adjust),
                    onClick = { adjust(selectedRow, 1) },
                ),
            ),
        )
    }
}

@Composable
fun SortFilterRoute(
    onClose: () -> Unit,
    viewModel: SortFilterViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SortFilterScreen(
        state = state,
        callbacks = SortFilterCallbacks(
            onAdjustSort = viewModel::adjustSort,
            onAdjustFilter = viewModel::adjustFilter,
            onClose = onClose,
        ),
    )
}

@androidx.annotation.StringRes
internal fun SortOrder.label(): Int = when (this) {
    SortOrder.NEWEST -> R.string.sort_newest
    SortOrder.OLDEST -> R.string.sort_oldest
    SortOrder.NAME -> R.string.sort_name
}

@androidx.annotation.StringRes
internal fun MediaFilter.label(): Int = when (this) {
    MediaFilter.ALL -> R.string.filter_all
    MediaFilter.IMAGES -> R.string.filter_images
    MediaFilter.VIDEOS -> R.string.filter_videos
}
