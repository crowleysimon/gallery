package com.crowleysimon.gallery.ui.screens.photos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.PartialAccessBanner
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.gallery.ui.components.TabStrip
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.screens.selection.SelectionActionsDialog
import com.crowleysimon.gallery.ui.screens.selection.SelectionMenuMode

data class PhotosCallbacks(
    val onFocus: (String) -> Unit,
    val onActivate: (MediaItem) -> Unit,
    val onCall: (MediaItem) -> Unit,
    val onTabSelected: (RootTab) -> Unit,
    val onSelectMore: () -> Unit,
    val onExit: () -> Unit,
    val onActions: (MediaItem) -> Unit,
    val onToggleSelection: (String) -> Unit,
    val onSelectAll: () -> Unit,
    val onClearSelection: () -> Unit,
    val onDoneSelection: () -> Unit,
    val onShare: (List<String>) -> Unit,
    val onDelete: (List<String>) -> Unit,
    val onLoadMore: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onEmptyActions: () -> Unit = {},
)

private enum class PhotosFocus { Grid, Banner, Tabs }

/**
 * The full-screen photos root: header, focusable tabs, optional partial-access
 * banner, the grid, and the hint bar last. Focus starts in the grid on a cold
 * entry and returns to the strip when the user arrived by switching tabs.
 *
 * Selection mode is owned by the view model; this screen owns only the two
 * modal menus. Call/Star/Back change meaning while selected, and the hardware
 * override mirrors the Compose key map.
 */
@Composable
fun PhotosScreen(
    state: PhotosUiState,
    callbacks: PhotosCallbacks,
    modifier: Modifier = Modifier,
    controller: AppController? = null,
) {
    val tabs = listOf(
        RootTab.PHOTOS to stringResource(R.string.title_photos),
        RootTab.ALBUMS to stringResource(R.string.title_albums),
        RootTab.FAVORITES to stringResource(R.string.title_favorites),
    )
    val gridFocus = remember { FocusRequester() }
    val stripFocus = remember { FocusRequester() }
    val bannerFocus = remember { FocusRequester() }
    val keyOwner = remember { Any() }
    var focusTarget by remember { mutableStateOf(PhotosFocus.Grid) }
    var entryFocusApplied by remember { mutableStateOf(false) }
    var wasLoading by remember { mutableStateOf(state.loading) }
    var selectionMenu by remember { mutableStateOf<SelectionMenuMode?>(null) }
    var menuWasOpen by remember { mutableStateOf(false) }
    val entryFocus = LocalRootEntryFocus.current
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val latestMenu by rememberUpdatedState(selectionMenu)
    val latestFocusTarget by rememberUpdatedState(focusTarget)
    val focusedItem = remember(state.groups, state.focusUri) {
        val items = state.groups.flatMap { it.items }
        items.firstOrNull { it.uri == state.focusUri } ?: items.firstOrNull()
    }

    // The dialog is modal hardware-wise too: a physical Call/Star must not run
    // the grid action behind it. Swallow those while it is open.
    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                if (latestMenu != null) {
                    when (key) {
                        HardwareKey.Call, HardwareKey.Star, HardwareKey.Pound -> true
                    }
                } else if (latestFocusTarget != PhotosFocus.Grid) {
                    // The tab strip and partial-access banner have no Call or
                    // actions role; do not run the grid's action behind them.
                    false
                } else {
                    when (key) {
                        HardwareKey.Star -> {
                            if (latestState.selectionMode) {
                                selectionMenu = SelectionMenuMode.MORE
                                true
                            } else {
                                focusedItemOf(latestState)?.let {
                                    latestCallbacks.onActions(it)
                                    true
                                } ?: run {
                                    if (!latestState.loading && latestState.groups.isEmpty()) {
                                        latestCallbacks.onEmptyActions()
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }
                        }

                        HardwareKey.Call -> {
                            if (latestState.selectionMode) {
                                selectionMenu = SelectionMenuMode.ACTIONS
                                true
                            } else {
                                focusedItemOf(latestState)?.let {
                                    latestCallbacks.onCall(it)
                                    true
                                } ?: false
                            }
                        }

                        HardwareKey.Pound -> {
                            latestCallbacks.onSearch()
                            true
                        }
                    }
                }
            }
        }
        onDispose { controller?.clearKeyOverride(keyOwner) }
    }

    // A delete or an explicit Done can leave selection mode while the menu is
    // open; the menu must not outlive the mode that gave it meaning.
    LaunchedEffect(state.selectionMode) {
        if (!state.selectionMode) selectionMenu = null
    }
    LaunchedEffect(selectionMenu) {
        if (selectionMenu == null && menuWasOpen) gridFocus.requestFocus()
        menuWasOpen = selectionMenu != null
    }

    BackHandler(enabled = state.selectionMode) {
        if (selectionMenu != null) {
            selectionMenu = null
        } else {
            callbacks.onDoneSelection()
        }
    }

    LaunchedEffect(state.loading, state.groups.isEmpty(), entryFocus) {
        if (entryFocusApplied) return@LaunchedEffect
        when {
            entryFocus == RootEntryFocus.Tabs -> {
                stripFocus.requestFocus()
                entryFocusApplied = true
            }

            // Every content branch (loading placeholders, empty message, grid)
            // attaches gridFocus, so this is safe before the first page too.
            else -> {
                gridFocus.requestFocus()
                entryFocusApplied = true
            }
        }
    }

    // Replacing the focused loading container with the grid drops focus; also
    // recover if TabStrip grabbed initial focus during loading on a Grid entry.
    LaunchedEffect(state.loading) {
        if (wasLoading && !state.loading && (focusTarget == PhotosFocus.Grid || entryFocus != RootEntryFocus.Tabs)) {
            gridFocus.requestFocus()
        }
        wasLoading = state.loading
    }

    // The banner can disappear when the user grants more access while it is
    // focused; hand focus back to the grid rather than dropping it.
    LaunchedEffect(state.partialAccess) {
        if (!state.partialAccess && focusTarget == PhotosFocus.Banner) {
            gridFocus.requestFocus()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || focusTarget != PhotosFocus.Grid) {
                        return@onPreviewKeyEvent false
                    }
                    when (event.key) {
                        Key.Pound -> {
                            if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                callbacks.onSearch()
                            }
                            true
                        }

                        Key.Multiply -> {
                            if (!state.loading && state.groups.isEmpty() && focusedItem == null) {
                                if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                    callbacks.onEmptyActions()
                                }
                                true
                            } else {
                                false
                            }
                        }

                        else -> false
                    }
                },
        ) {
            ScreenHeader(
                title = stringResource(R.string.title_photos),
                subtitle = if (state.selectionMode) {
                    pluralStringResource(
                        R.plurals.photos_selected,
                        state.selectedUris.size,
                        state.selectedUris.size,
                    )
                } else {
                    pluralStringResource(R.plurals.photos_count, state.total, state.total)
                },
            )
            TabStrip(
                tabs = tabs,
                selected = RootTab.PHOTOS,
                onSelect = callbacks.onTabSelected,
                modifier = Modifier
                    .focusRequester(stripFocus)
                    .onFocusChanged { if (it.isFocused) focusTarget = PhotosFocus.Tabs },
                onDown = { gridFocus.requestFocus() },
            )
            MediaUnavailableBanner(visible = state.unavailable, onRetry = callbacks.onRetry)
            if (state.partialAccess) {
                PartialAccessBanner(
                    focused = focusTarget == PhotosFocus.Banner,
                    focusRequester = bannerFocus,
                    onFocused = { if (it) focusTarget = PhotosFocus.Banner },
                    onSelectMore = callbacks.onSelectMore,
                    onUp = { stripFocus.requestFocus() },
                    onDown = { gridFocus.requestFocus() },
                )
            }
            PhotosContent(
                state = state,
                callbacks = callbacks,
                gridFocus = gridFocus,
                onGridFocusChanged = { if (it) focusTarget = PhotosFocus.Grid },
                onSelectionActions = { selectionMenu = SelectionMenuMode.ACTIONS },
                onSelectionMore = { selectionMenu = SelectionMenuMode.MORE },
                onUp = {
                    if (state.selectionMode) {
                        // Selection wraps within the grid; it cannot wander to the
                        // app chrome and leave a selected grid behind.
                        false
                    } else {
                        if (state.partialAccess) {
                            bannerFocus.requestFocus()
                        } else {
                            stripFocus.requestFocus()
                        }
                        true
                    }
                },
                modifier = Modifier.weight(1f),
            )
            if (selectionMenu == null) {
                HintBar(
                    hints = when (focusTarget) {
                        PhotosFocus.Tabs -> listOf(
                            Hint(
                                key = "▼",
                                label = stringResource(R.string.hint_grid),
                                onClick = { gridFocus.requestFocus() },
                            ),
                        )

                        PhotosFocus.Banner -> listOf(
                            Hint(
                                key = "▲",
                                label = stringResource(R.string.hint_tabs),
                                onClick = { stripFocus.requestFocus() },
                            ),
                        )

                        PhotosFocus.Grid -> buildList {
                            if (state.selectionMode) {
                                add(
                                    Hint(
                                        key = "Call",
                                        label = stringResource(R.string.hint_actions),
                                        onClick = { selectionMenu = SelectionMenuMode.ACTIONS },
                                    ),
                                )
                                add(
                                    Hint(
                                        key = "*",
                                        label = stringResource(R.string.hint_more),
                                        onClick = { selectionMenu = SelectionMenuMode.MORE },
                                    ),
                                )
                                add(
                                    Hint(
                                        key = "#",
                                        label = stringResource(R.string.title_search),
                                        onClick = callbacks.onSearch,
                                    ),
                                )
                            } else {
                                focusedItem?.let { item ->
                                    add(
                                        Hint(
                                            key = "Call",
                                            label = stringResource(
                                                if (item.type == MediaType.VIDEO) {
                                                    R.string.hint_play
                                                } else {
                                                    R.string.actions_slideshow
                                                },
                                            ),
                                            onClick = { callbacks.onCall(item) },
                                        ),
                                    )
                                    add(
                                        Hint(
                                            key = "*",
                                            label = stringResource(R.string.hint_actions),
                                            onClick = { callbacks.onActions(item) },
                                        ),
                                    )
                                }
                                if (focusedItem == null && !state.loading && state.groups.isEmpty()) {
                                    add(
                                        Hint(
                                            key = "*",
                                            label = stringResource(R.string.hint_actions),
                                            onClick = callbacks.onEmptyActions,
                                        ),
                                    )
                                }
                                if (focusedItem != null || !state.loading) {
                                    add(
                                        Hint(
                                            key = "#",
                                            label = stringResource(R.string.title_search),
                                            onClick = callbacks.onSearch,
                                        ),
                                    )
                                }
                                add(
                                    Hint(
                                        key = "▲",
                                        label = stringResource(R.string.hint_tabs),
                                        onClick = { stripFocus.requestFocus() },
                                    ),
                                )
                            }
                        }
                    },
                )
            }
        }

        val menu = selectionMenu
        if (menu != null) {
            SelectionActionsDialog(
                mode = menu,
                onShare = {
                    if (state.selectedUris.isNotEmpty()) callbacks.onShare(state.selectedUris)
                },
                onDelete = {
                    if (state.selectedUris.isNotEmpty()) callbacks.onDelete(state.selectedUris)
                },
                onSelectAll = callbacks.onSelectAll,
                onClearSelection = callbacks.onClearSelection,
                onDone = callbacks.onDoneSelection,
                onDismiss = { selectionMenu = null },
            )
        }
    }
}

private fun focusedItemOf(state: PhotosUiState): MediaItem? {
    val items = state.groups.flatMap { it.items }
    return items.firstOrNull { it.uri == state.focusUri } ?: items.firstOrNull()
}

@Composable
fun PhotosRoute(
    onActivate: (MediaItem) -> Unit,
    onCall: (MediaItem) -> Unit,
    onTabSelected: (RootTab) -> Unit,
    onSelectMore: () -> Unit,
    onExit: () -> Unit,
    onActions: (MediaItem) -> Unit,
    onShare: (List<String>) -> Unit,
    onDelete: (List<String>) -> Unit,
    onSearch: () -> Unit = {},
    onEmptyActions: () -> Unit = {},
    controller: AppController? = null,
    viewModel: PhotosViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PhotosScreen(
        state = state,
        callbacks = PhotosCallbacks(
            onFocus = viewModel::focus,
            onActivate = onActivate,
            onCall = onCall,
            onTabSelected = onTabSelected,
            onSelectMore = onSelectMore,
            onExit = onExit,
            onActions = onActions,
            onToggleSelection = viewModel::toggleSelection,
            onSelectAll = viewModel::selectAll,
            onClearSelection = viewModel::clearSelection,
            onDoneSelection = viewModel::exitSelection,
            onShare = onShare,
            onDelete = onDelete,
            onLoadMore = viewModel::loadMore,
            onRetry = viewModel::refresh,
            onSearch = onSearch,
            onEmptyActions = onEmptyActions,
        ),
        controller = controller,
    )
}
