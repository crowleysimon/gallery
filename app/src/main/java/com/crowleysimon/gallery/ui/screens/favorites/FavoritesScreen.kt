package com.crowleysimon.gallery.ui.screens.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.ui.components.AppGrid
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.gallery.ui.components.LoadingGrid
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

data class FavoritesCallbacks(
    val onFocus: (String) -> Unit,
    val onActivate: (MediaItem) -> Unit,
    val onCall: (MediaItem) -> Unit,
    val onTabSelected: (RootTab) -> Unit,
    val onSelectMore: () -> Unit,
    val onExit: () -> Unit,
    val onActions: (MediaItem) -> Unit,
    val onLoadMore: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onEmptyActions: () -> Unit = {},
)

private enum class FavoritesFocus { Grid, Banner, Tabs }

/**
 * The full-screen Favorites root: header, focusable tabs, optional partial
 * banner, the favorites grid and the hint bar last. Selection mode is not
 * implemented here yet, so no Select action is offered.
 */
@Composable
fun FavoritesScreen(
    state: FavoritesUiState,
    callbacks: FavoritesCallbacks,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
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
    var focusTarget by remember { mutableStateOf(FavoritesFocus.Grid) }
    var entryFocusApplied by remember { mutableStateOf(false) }
    var wasLoading by remember { mutableStateOf(state.loading) }
    var hadContent by remember { mutableStateOf(state.groups.isNotEmpty()) }
    val entryFocus = LocalRootEntryFocus.current
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val latestFocusTarget by rememberUpdatedState(focusTarget)
    val focusedItem = remember(state.groups, state.focusUri) {
        focusedItemOf(state)
    }

    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                if (latestFocusTarget != FavoritesFocus.Grid) {
                    false
                } else {
                    when (key) {
                        HardwareKey.Star -> focusedItemOf(latestState)?.let {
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

                        HardwareKey.Call -> focusedItemOf(latestState)?.let {
                            latestCallbacks.onCall(it)
                            true
                        } ?: false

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

    BackHandler { callbacks.onExit() }

    LaunchedEffect(entryFocus) {
        if (entryFocusApplied) return@LaunchedEffect
        if (entryFocus == RootEntryFocus.Tabs) {
            stripFocus.requestFocus()
        } else {
            gridFocus.requestFocus()
        }
        entryFocusApplied = true
    }

    LaunchedEffect(state.loading) {
        if (wasLoading && !state.loading && focusTarget == FavoritesFocus.Grid) {
            gridFocus.requestFocus()
        }
        wasLoading = state.loading
    }

    // Unfavoriting the last item swaps the grid for the empty message; keep a
    // focus target so Up still reaches the tabs.
    LaunchedEffect(state.groups.isEmpty()) {
        if (state.groups.isNotEmpty()) {
            hadContent = true
        } else if (hadContent && !state.loading && focusTarget == FavoritesFocus.Grid) {
            gridFocus.requestFocus()
        }
    }

    LaunchedEffect(state.partialAccess) {
        if (!state.partialAccess && focusTarget == FavoritesFocus.Banner) {
            gridFocus.requestFocus()
        }
    }

    fun focusUpTarget() {
        if (state.partialAccess) bannerFocus.requestFocus() else stripFocus.requestFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || focusTarget != FavoritesFocus.Grid) {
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
            title = stringResource(R.string.title_favorites),
            subtitle = pluralStringResource(R.plurals.photos_count, state.total, state.total),
        )
        TabStrip(
            tabs = tabs,
            selected = RootTab.FAVORITES,
            onSelect = callbacks.onTabSelected,
            modifier = Modifier
                .focusRequester(stripFocus)
                .onFocusChanged { if (it.isFocused) focusTarget = FavoritesFocus.Tabs },
            onDown = { gridFocus.requestFocus() },
        )
        if (state.partialAccess) {
            PartialAccessBanner(
                focused = focusTarget == FavoritesFocus.Banner,
                focusRequester = bannerFocus,
                onFocused = { if (it) focusTarget = FavoritesFocus.Banner },
                onSelectMore = callbacks.onSelectMore,
                onUp = { stripFocus.requestFocus() },
                onDown = { gridFocus.requestFocus() },
            )
        }

        MediaUnavailableBanner(visible = state.unavailable, onRetry = onRetry)
        val contentModifier = Modifier
            .weight(1f)
            .fillMaxSize()
            .onFocusChanged { if (it.isFocused) focusTarget = FavoritesFocus.Grid }

        when {
            state.loading && state.groups.isEmpty() -> Box(
                modifier = contentModifier
                    .testTag("favorites-grid-loading")
                    .focusRequester(gridFocus)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                            focusUpTarget()
                            true
                        } else {
                            false
                        }
                    },
            ) {
                LoadingGrid(columns = state.columns, modifier = Modifier.fillMaxSize())
            }

            state.groups.isEmpty() -> EmptyState(
                title = stringResource(R.string.favorites_empty),
                modifier = contentModifier
                    .testTag("favorites-empty")
                    .focusRequester(gridFocus)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                            focusUpTarget()
                            true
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
                onActivate = callbacks.onActivate,
                onCall = callbacks.onCall,
                onMore = { focusedItem?.let(callbacks.onActions) },
                onLoadMore = callbacks.onLoadMore,
                favoriteUris = state.favoriteUris,
                testTag = "favorites-grid",
                onUp = {
                    focusUpTarget()
                    true
                },
                modifier = contentModifier.focusRequester(gridFocus),
            )
        }

        HintBar(
            hints = when (focusTarget) {
                FavoritesFocus.Tabs -> listOf(
                    Hint(
                        key = "▼",
                        label = stringResource(R.string.hint_grid),
                        onClick = { gridFocus.requestFocus() },
                    ),
                )

                FavoritesFocus.Banner -> listOf(
                    Hint(
                        key = "▲",
                        label = stringResource(R.string.hint_tabs),
                        onClick = { stripFocus.requestFocus() },
                    ),
                )

                FavoritesFocus.Grid -> buildList {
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
            },
        )
    }
}

private fun focusedItemOf(state: FavoritesUiState): MediaItem? {
    val items = state.groups.flatMap { it.items }
    return items.firstOrNull { it.uri == state.focusUri } ?: items.firstOrNull()
}

@Composable
fun FavoritesRoute(
    onActivate: (MediaItem) -> Unit,
    onCall: (MediaItem) -> Unit,
    onTabSelected: (RootTab) -> Unit,
    onSelectMore: () -> Unit,
    onExit: () -> Unit,
    onActions: (MediaItem) -> Unit,
    onSearch: () -> Unit = {},
    onEmptyActions: () -> Unit = {},
    controller: AppController? = null,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FavoritesScreen(
        state = state,
        callbacks = FavoritesCallbacks(
            onFocus = viewModel::focus,
            onActivate = onActivate,
            onCall = onCall,
            onTabSelected = onTabSelected,
            onSelectMore = onSelectMore,
            onExit = onExit,
            onActions = onActions,
            onSearch = onSearch,
            onEmptyActions = onEmptyActions,
            onLoadMore = viewModel::loadMore,
        ),
        controller = controller,
        onRetry = viewModel::refresh,
    )
}
