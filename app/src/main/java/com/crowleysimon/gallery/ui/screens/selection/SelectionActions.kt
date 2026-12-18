package com.crowleysimon.gallery.ui.screens.selection

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.ui.components.NumberedMenuEntry
import com.crowleysimon.gallery.ui.components.NumberedMenuOverlay

enum class SelectionMenuMode { ACTIONS, MORE }

/**
 * Call = Share/Delete; Star = Select all / Clear / Done. Both are small
 * numbered overlays; Back dismisses either without leaving selection mode.
 */
@Composable
fun SelectionActionsDialog(
    mode: SelectionMenuMode,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when (mode) {
        SelectionMenuMode.ACTIONS -> stringResource(R.string.title_actions)
        SelectionMenuMode.MORE -> stringResource(R.string.title_selection)
    }
    val entries = when (mode) {
        SelectionMenuMode.ACTIONS -> listOf(
            NumberedMenuEntry(R.string.actions_share, onSelect = onShare),
            NumberedMenuEntry(R.string.actions_delete, onSelect = onDelete),
        )

        SelectionMenuMode.MORE -> listOf(
            NumberedMenuEntry(R.string.selection_select_all, onSelect = onSelectAll),
            NumberedMenuEntry(R.string.selection_clear, onSelect = onClearSelection),
            NumberedMenuEntry(R.string.selection_done, onSelect = onDone),
        )
    }

    NumberedMenuOverlay(
        title = title,
        entries = entries,
        onDismiss = onDismiss,
        cancelLabel = stringResource(R.string.common_cancel),
        testTag = "selection-dialog",
    )
}
