package com.crowleysimon.gallery.ui.screens.albums

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.family.ui.components.MutedText
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.gallery.ui.components.NumberedMenuDialog
import com.crowleysimon.gallery.ui.components.NumberedMenuEntry
import com.crowleysimon.gallery.ui.components.PartialAccessBanner
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.gallery.ui.components.TabStrip
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.RootTab

data class AlbumsCallbacks(
    val onOpenAlbum: (Bucket) -> Unit,
    val onTabSelected: (RootTab) -> Unit,
    val onSelectMore: () -> Unit,
    val onExit: () -> Unit,
    val onSearch: () -> Unit = {},
    val onEmptyActions: () -> Unit = {},
    val onSlideshow: (Bucket) -> Unit = {},
    val onRetry: () -> Unit = {},
)

private enum class AlbumsFocus { List, Banner, Tabs }

/**
 * The full-screen Albums root: header, focusable tabs, optional partial banner,
 * the bucket list and the hint bar last. OK/Call open the selected album; `*`
 * opens a menu offering Open and Slideshow for the selected album.
 */
@Composable
fun AlbumsScreen(
    state: AlbumsUiState,
    callbacks: AlbumsCallbacks,
    modifier: Modifier = Modifier,
    controller: AppController? = null,
) {
    val tabs = listOf(
        RootTab.PHOTOS to stringResource(R.string.title_photos),
        RootTab.ALBUMS to stringResource(R.string.title_albums),
        RootTab.FAVORITES to stringResource(R.string.title_favorites),
    )
    val listFocus = remember { FocusRequester() }
    val stripFocus = remember { FocusRequester() }
    val bannerFocus = remember { FocusRequester() }
    val keyOwner = remember { Any() }
    var focusTarget by remember { mutableStateOf(AlbumsFocus.List) }
    var entryFocusApplied by remember { mutableStateOf(false) }
    var wasLoading by remember { mutableStateOf(state.loading) }
    var hadContent by remember { mutableStateOf(state.buckets.isNotEmpty()) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var menuBucket by remember { mutableStateOf<Bucket?>(null) }
    val entryFocus = LocalRootEntryFocus.current
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val latestMenu by rememberUpdatedState(menuBucket)
    val latestFocusTarget by rememberUpdatedState(focusTarget)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    val selectedBucket = state.buckets.getOrNull(selectedIndex.coerceIn(0, state.buckets.lastIndex.coerceAtLeast(0)))

    fun focusUpTarget() {
        if (state.partialAccess) bannerFocus.requestFocus() else stripFocus.requestFocus()
    }

    LaunchedEffect(state.buckets.size) {
        if (selectedIndex > state.buckets.lastIndex) {
            selectedIndex = state.buckets.lastIndex.coerceAtLeast(0)
        }
    }

    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                if (latestMenu != null) {
                    when (key) {
                        HardwareKey.Call, HardwareKey.Star, HardwareKey.Pound -> true
                    }
                } else if (latestFocusTarget != AlbumsFocus.List) {
                    false
                } else {
                    when (key) {
                        HardwareKey.Star -> {
                            val bucket = latestState.buckets.getOrNull(
                                latestSelectedIndex.coerceIn(
                                    0,
                                    latestState.buckets.lastIndex.coerceAtLeast(0),
                                ),
                            )
                            if (bucket != null) {
                                menuBucket = bucket
                                true
                            } else if (!latestState.loading && latestState.buckets.isEmpty()) {
                                latestCallbacks.onEmptyActions()
                                true
                            } else {
                                false
                            }
                        }

                        HardwareKey.Call -> {
                            val bucket = latestState.buckets.getOrNull(
                                latestSelectedIndex.coerceIn(
                                    0,
                                    latestState.buckets.lastIndex.coerceAtLeast(0),
                                ),
                            )
                            bucket?.let {
                                latestCallbacks.onOpenAlbum(it)
                                true
                            } ?: false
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

    BackHandler(enabled = menuBucket == null) { callbacks.onExit() }

    LaunchedEffect(entryFocus) {
        if (entryFocusApplied) return@LaunchedEffect
        if (entryFocus == RootEntryFocus.Tabs) {
            stripFocus.requestFocus()
        } else {
            listFocus.requestFocus()
        }
        entryFocusApplied = true
    }

    LaunchedEffect(state.loading) {
        if (wasLoading && !state.loading && focusTarget == AlbumsFocus.List) {
            listFocus.requestFocus()
        }
        wasLoading = state.loading
    }

    // Deleting the last bucket swaps the list for the empty message. Hand
    // focus to that focusable state so Up still reaches the tabs.
    LaunchedEffect(state.buckets.isEmpty()) {
        if (state.buckets.isNotEmpty()) {
            hadContent = true
        } else if (hadContent && !state.loading && focusTarget == AlbumsFocus.List) {
            listFocus.requestFocus()
        }
    }

    LaunchedEffect(state.partialAccess) {
        if (!state.partialAccess && focusTarget == AlbumsFocus.Banner) {
            listFocus.requestFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || focusTarget != AlbumsFocus.List) {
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
                        if (!state.loading && state.buckets.isEmpty()) {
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
            title = stringResource(R.string.title_albums),
            subtitle = pluralStringResource(
                R.plurals.albums_count,
                state.buckets.size,
                state.buckets.size,
            ),
        )
        TabStrip(
            tabs = tabs,
            selected = RootTab.ALBUMS,
            onSelect = callbacks.onTabSelected,
            modifier = Modifier
                .focusRequester(stripFocus)
                .onFocusChanged { if (it.isFocused) focusTarget = AlbumsFocus.Tabs },
            onDown = { listFocus.requestFocus() },
        )
        if (state.partialAccess) {
            PartialAccessBanner(
                focused = focusTarget == AlbumsFocus.Banner,
                focusRequester = bannerFocus,
                onFocused = { if (it) focusTarget = AlbumsFocus.Banner },
                onSelectMore = callbacks.onSelectMore,
                onUp = { stripFocus.requestFocus() },
                onDown = { listFocus.requestFocus() },
            )
        }

        MediaUnavailableBanner(visible = state.unavailable, onRetry = callbacks.onRetry)
        val contentModifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .onFocusChanged { if (it.isFocused) focusTarget = AlbumsFocus.List }

        when {
            state.loading && state.buckets.isEmpty() -> Box(
                modifier = contentModifier
                    .testTag("albums-loading")
                    .focusRequester(listFocus)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                            focusUpTarget()
                            true
                        } else {
                            false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                MutedText(text = stringResource(R.string.albums_loading))
            }

            state.buckets.isEmpty() -> EmptyState(
                title = stringResource(R.string.albums_empty),
                modifier = contentModifier
                    .testTag("albums-empty")
                    .focusRequester(listFocus)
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

            else -> DpadList(
                items = state.buckets,
                keyOf = { it.id },
                selectedIndex = selectedIndex,
                onSelectedIndexChange = { selectedIndex = it },
                onConfirm = { callbacks.onOpenAlbum(it) },
                autoFocus = false,
                onVerticalMove = { index, down ->
                    if (!down && index == 0) {
                        focusUpTarget()
                        true
                    } else {
                        false
                    }
                },
                modifier = contentModifier
                    .testTag("albums-list")
                    .focusRequester(listFocus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Multiply -> {
                                if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                    selectedBucket?.let { menuBucket = it }
                                }
                                true
                            }

                            Key.Call -> {
                                if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                    selectedBucket?.let { callbacks.onOpenAlbum(it) }
                                }
                                true
                            }

                            else -> false
                        }
                    },
                row = { bucket, focused ->
                    BucketRow(
                        bucket = bucket,
                        focused = focused,
                        onOpen = {
                            selectedIndex = state.buckets.indexOf(bucket).coerceAtLeast(0)
                            callbacks.onOpenAlbum(bucket)
                        },
                    )
                },
            )
        }

        if (menuBucket == null) {
            HintBar(
                hints = when (focusTarget) {
                    AlbumsFocus.Tabs -> listOf(
                        Hint(
                            key = "▼",
                            label = stringResource(R.string.hint_grid),
                            onClick = { listFocus.requestFocus() },
                        ),
                    )

                    AlbumsFocus.Banner -> listOf(
                        Hint(
                            key = "▲",
                            label = stringResource(R.string.hint_tabs),
                            onClick = { stripFocus.requestFocus() },
                        ),
                    )

                    AlbumsFocus.List -> buildList {
                        if (selectedBucket != null) {
                            add(
                                Hint(
                                    key = "Call",
                                    label = stringResource(R.string.hint_open),
                                    onClick = { callbacks.onOpenAlbum(selectedBucket) },
                                ),
                            )
                            add(
                                Hint(
                                    key = "*",
                                    label = stringResource(R.string.hint_actions),
                                    onClick = { menuBucket = selectedBucket },
                                ),
                            )
                        }
                        if (selectedBucket == null && !state.loading && state.buckets.isEmpty()) {
                            add(
                                Hint(
                                    key = "*",
                                    label = stringResource(R.string.hint_actions),
                                    onClick = callbacks.onEmptyActions,
                                ),
                            )
                        }
                        if (selectedBucket != null || !state.loading) {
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

    menuBucket?.let { bucket ->
        NumberedMenuDialog(
            title = bucket.name,
            entries = listOf(
                NumberedMenuEntry(R.string.hint_open) {
                    callbacks.onOpenAlbum(bucket)
                },
                NumberedMenuEntry(R.string.actions_slideshow) {
                    callbacks.onSlideshow(bucket)
                },
            ),
            onDismiss = { menuBucket = null },
        )
    }
}

@Composable
private fun BucketRow(
    bucket: Bucket,
    focused: Boolean,
    onOpen: () -> Unit,
) {
    FocusableRow(focused = focused, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                bucket.coverUri?.let { cover ->
                    AsyncImage(
                        model = cover,
                        contentDescription = bucket.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = bucket.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
                Text(
                    text = pluralStringResource(R.plurals.photos_count, bucket.count, bucket.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun AlbumsRoute(
    onOpenAlbum: (Bucket) -> Unit,
    onTabSelected: (RootTab) -> Unit,
    onSelectMore: () -> Unit,
    onExit: () -> Unit,
    onSearch: () -> Unit = {},
    onEmptyActions: () -> Unit = {},
    onSlideshow: (Bucket) -> Unit = {},
    controller: AppController? = null,
    viewModel: AlbumsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlbumsScreen(
        state = state,
        callbacks = AlbumsCallbacks(
            onOpenAlbum = onOpenAlbum,
            onTabSelected = onTabSelected,
            onSelectMore = onSelectMore,
            onExit = onExit,
            onSearch = onSearch,
            onEmptyActions = onEmptyActions,
            onSlideshow = onSlideshow,
            onRetry = viewModel::refresh,
        ),
        controller = controller,
    )
}
