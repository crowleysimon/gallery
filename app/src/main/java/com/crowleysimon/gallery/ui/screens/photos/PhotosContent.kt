package com.crowleysimon.gallery.ui.screens.photos

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.ui.components.AppGrid
import com.crowleysimon.gallery.ui.components.LoadingGrid
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.icons.FamilyIcons

/**
 * The photos tab's content area: placeholders while the first page loads, a
 * short message for an empty library, otherwise the date-grouped grid.
 *
 * The grid's own keys keep moving while selection is active; only OK, Call and
 * Star change meaning, so they are swapped here rather than duplicated in a
 * second grid.
 */
@Composable
fun PhotosContent(
    state: PhotosUiState,
    callbacks: PhotosCallbacks,
    gridFocus: FocusRequester,
    onGridFocusChanged: (Boolean) -> Unit,
    onSelectionActions: () -> Unit,
    onSelectionMore: () -> Unit,
    onUp: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val focusedItem = state.groups.flatMap { it.items }
        .firstOrNull { it.uri == state.focusUri }
        ?: state.groups.flatMap { it.items }.firstOrNull()

    when {
        state.loading && state.groups.isEmpty() -> Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("photo-grid-loading")
                .focusRequester(gridFocus)
                .onFocusChanged { onGridFocusChanged(it.isFocused) }
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                        if (state.selectionMode) false else onUp()
                    } else {
                        false
                    }
                },
        ) {
            // The loading tiles are a real focus target: TabStrip Down, the
            // grid hint and banner Down all point at gridFocus even before the
            // first page arrives.
            LoadingGrid(
                columns = state.columns,
                modifier = Modifier.fillMaxSize(),
            )
        }

        state.groups.isEmpty() -> EmptyState(
            title = stringResource(R.string.photos_empty),
            icon = FamilyIcons.FileImage,
            modifier = modifier
                .fillMaxSize()
                .testTag("photos-empty")
                .focusRequester(gridFocus)
                .onFocusChanged { onGridFocusChanged(it.isFocused) }
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                        if (state.selectionMode) false else onUp()
                    } else {
                        false
                    }
                },
        )

        else -> AppGrid(
            groups = state.groups,
            columns = state.columns,
            focusedUri = state.focusUri,
            onFocus = callbacks.onFocus,
            onActivate = if (state.selectionMode) {
                { item -> callbacks.onToggleSelection(item.uri) }
            } else {
                callbacks.onActivate
            },
            onCall = if (state.selectionMode) {
                { onSelectionActions() }
            } else {
                callbacks.onCall
            },
            onMore = if (state.selectionMode) {
                onSelectionMore
            } else {
                {
                    focusedItem?.let { callbacks.onActions(it) }
                    Unit
                }
            },
            onLoadMore = callbacks.onLoadMore,
            // Up must keep wrapping inside the selected grid rather than
            // escaping to the tab strip.
            onUp = if (state.selectionMode) null else onUp,
            selectionMode = state.selectionMode,
            selectedUris = state.selectedUris.toSet(),
            favoriteUris = state.favoriteUris,
            modifier = modifier
                .focusRequester(gridFocus)
                .onFocusChanged { onGridFocusChanged(it.isFocused) },
        )
    }
}
