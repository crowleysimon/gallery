package com.crowleysimon.gallery.ui.screens.albums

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
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.gallery.ui.components.LoadingGrid
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey

data class AlbumContentsCallbacks(
    val onFocus: (String) -> Unit,
    val onActivate: (MediaItem) -> Unit,
    val onCall: (MediaItem) -> Unit,
    val onActions: (MediaItem) -> Unit,
    val onBack: () -> Unit,
    val onLoadMore: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSearch: () -> Unit = {},
)

/**
 * One album's pushed grid: header, no tab strip, the wrapped grid, and Back to
 * Albums. Selection mode is not implemented here yet, so it is not advertised;
 * Call plays a video or starts a photo slideshow, and # opens Search.
 */
@Composable
fun AlbumContentsScreen(
    state: AlbumContentsUiState,
    callbacks: AlbumContentsCallbacks,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    controller: AppController? = null,
) {
    val gridFocus = remember { FocusRequester() }
    val keyOwner = remember { Any() }
    var wasLoading by remember { mutableStateOf(state.loading) }
    var hadContent by remember { mutableStateOf(state.groups.isNotEmpty()) }
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val focusedItem = remember(state.groups, state.focusUri) {
        focusedItemOf(state)
    }

    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                when (key) {
                    HardwareKey.Star -> focusedItemOf(latestState)?.let {
                        latestCallbacks.onActions(it)
                        true
                    } ?: false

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
        onDispose { controller?.clearKeyOverride(keyOwner) }
    }

    BackHandler { callbacks.onBack() }

    LaunchedEffect(Unit) { gridFocus.requestFocus() }
    LaunchedEffect(state.loading) {
        if (wasLoading && !state.loading) gridFocus.requestFocus()
        wasLoading = state.loading
    }
    // Deleting the last item swaps the grid for the empty message; keep the
    // empty state focusable so Back and the hardware keys still work.
    LaunchedEffect(state.groups.isEmpty()) {
        if (state.groups.isNotEmpty()) {
            hadContent = true
        } else if (hadContent && !state.loading) {
            gridFocus.requestFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Pound) {
                    if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                        callbacks.onSearch()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        ScreenHeader(
            title = state.title,
            subtitle = pluralStringResource(R.plurals.photos_count, state.total, state.total),
        )

        MediaUnavailableBanner(visible = state.unavailable, onRetry = onRetry)
        val contentModifier = Modifier
            .weight(1f)
            .fillMaxSize()

        when {
            state.loading && state.groups.isEmpty() -> Box(
                modifier = contentModifier
                    .testTag("album-grid-loading")
                    .focusRequester(gridFocus)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.DirectionUp || event.key == Key.DirectionDown)
                        ) {
                            true
                        } else {
                            false
                        }
                    },
            ) {
                LoadingGrid(columns = state.columns, modifier = Modifier.fillMaxSize())
            }

            state.groups.isEmpty() -> EmptyState(
                title = stringResource(R.string.album_empty),
                modifier = contentModifier
                    .testTag("album-empty")
                    .focusRequester(gridFocus)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.DirectionUp || event.key == Key.DirectionDown)
                        ) {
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
                testTag = "album-grid",
                // No tabs here: Up/Down wrap inside the album grid.
                onUp = null,
                modifier = contentModifier.focusRequester(gridFocus),
            )
        }

        HintBar(
            hints = buildList {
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
                if (focusedItem != null || !state.loading) {
                    add(
                        Hint(
                            key = "#",
                            label = stringResource(R.string.title_search),
                            onClick = callbacks.onSearch,
                        ),
                    )
                }
            },
        )
    }
}

private fun focusedItemOf(state: AlbumContentsUiState): MediaItem? {
    val items = state.groups.flatMap { it.items }
    return items.firstOrNull { it.uri == state.focusUri } ?: items.firstOrNull()
}

@Composable
fun AlbumContentsRoute(
    bucketId: String,
    onBack: () -> Unit,
    onOpenViewer: (MediaItem) -> Unit,
    onCall: (MediaItem) -> Unit,
    onActions: (MediaItem) -> Unit,
    onSearch: () -> Unit = {},
    controller: AppController? = null,
    bucketName: String? = null,
    viewModel: AlbumContentsViewModel = hiltViewModel(),
) {
    LaunchedEffect(bucketId, bucketName) { viewModel.start(bucketId, bucketName) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    AlbumContentsScreen(
        state = state,
        callbacks = AlbumContentsCallbacks(
            onFocus = viewModel::focus,
            onActivate = onOpenViewer,
            onCall = onCall,
            onActions = onActions,
            onBack = onBack,
            onLoadMore = viewModel::loadMore,
            onRetry = { viewModel.refresh() },
            onSearch = onSearch,
        ),
        controller = controller,
        onRetry = viewModel::refresh,
    )
}
