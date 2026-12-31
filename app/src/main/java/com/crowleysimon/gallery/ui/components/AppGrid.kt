package com.crowleysimon.gallery.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.crowleysimon.gallery.domain.DateGroupLabel
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.GridMovement
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.ui.format.text
import kotlinx.coroutines.flow.distinctUntilChanged

private sealed interface GridEntry {
    val key: String
}

private data class HeaderEntry(override val key: String, val title: DateGroupLabel) : GridEntry

private data class TileEntry(val item: MediaItem) : GridEntry {
    override val key: String get() = item.uri
}

/**
 * A date-grouped photo grid with one focus target.
 *
 * The grid container owns the D-pad: directions move a row-major index through
 * [GridMovement] (so rows wrap and Down on the last row returns to the newest
 * item), while tiles themselves are tappable but non-focusable. Header rows
 * span every column and have no focus index of their own.
 */
@Composable
fun AppGrid(
    groups: List<GalleryGroup>,
    columns: Int,
    focusedUri: String?,
    onFocus: (String) -> Unit,
    onActivate: (MediaItem) -> Unit,
    onCall: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onUp: (() -> Boolean)? = null,
    onLoadMore: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selectedUris: Set<String> = emptySet(),
    favoriteUris: Set<String> = emptySet(),
    testTag: String = "photo-grid",
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val items = remember(groups) { groups.flatMap { it.items } }
    val groupSizes = remember(groups) {
        buildList {
            var current = 0
            groups.forEach { group ->
                if (group.title != null && current > 0) {
                    add(current)
                    current = 0
                }
                current += group.items.size
            }
            if (current > 0) add(current)
        }
    }
    val entries = remember(groups) {
        buildList {
            groups.forEach { group ->
                group.title?.let { title -> add(HeaderEntry("header:$title", title)) }
                group.items.forEach { add(TileEntry(it)) }
            }
        }
    }
    val focusedIndex = remember(items, focusedUri) {
        items.indexOfFirst { it.uri == focusedUri }.takeIf { it >= 0 } ?: 0
    }
    val effectiveFocusUri = items.getOrNull(focusedIndex)?.uri
    val focusedEntryIndex = remember(entries, effectiveFocusUri) {
        entries.indexOfFirst { entry ->
            entry is TileEntry && entry.item.uri == effectiveFocusUri
        }
    }

    val loadMore by rememberUpdatedState(onLoadMore)

    LaunchedEffect(focusedEntryIndex) {
        if (focusedEntryIndex >= 0) {
            val visible = gridState.layoutInfo.visibleItemsInfo.any { it.index == focusedEntryIndex }
            if (!visible) gridState.animateScrollToItem(focusedEntryIndex)
        }
    }

    LaunchedEffect(gridState, entries.size, columns) {
        if (onLoadMore == null) return@LaunchedEffect
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (lastVisible >= entries.lastIndex - columns * 2) loadMore?.invoke()
            }
    }

    val resources = LocalResources.current
    var hasFocus by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val density = LocalDensity.current
    val gapPx = with(density) { 2.dp.roundToPx() }
    val tilePx = galleryGridTilePx(
        screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() },
        columns = columns,
        gapPx = gapPx,
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceAtLeast(1)),
        state = gridState,
        contentPadding = PaddingValues(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
            .onFocusChanged { focusState ->
                hasFocus = focusState.isFocused
                if (focusState.isFocused) {
                    items.getOrNull(focusedIndex)?.let { item ->
                        if (item.uri != focusedUri) onFocus(item.uri)
                    }
                }
            }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (items.isEmpty()) return@onPreviewKeyEvent false

                when (event.key) {
                    Key.DirectionUp -> {
                        if (
                            GridMovement.isFirstRow(focusedIndex, groupSizes, columns) &&
                            onUp != null
                        ) {
                            onUp()
                        } else {
                            moveFocus(
                                target = GridMovement.move(
                                    index = focusedIndex,
                                    groupSizes = groupSizes,
                                    columns = columns,
                                    keyCode = event.nativeKeyEvent.keyCode,
                                ),
                                items = items,
                                onFocus = onFocus,
                            )
                        }
                        true
                    }

                    Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {
                        moveFocus(
                            target = GridMovement.move(
                                index = focusedIndex,
                                groupSizes = groupSizes,
                                columns = columns,
                                keyCode = event.nativeKeyEvent.keyCode,
                            ),
                            items = items,
                            onFocus = onFocus,
                        )
                        true
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            items.getOrNull(focusedIndex)?.let(onActivate)
                        }
                        true
                    }

                    Key.Call -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            items.getOrNull(focusedIndex)?.let(onCall)
                        }
                        true
                    }

                    Key.Multiply -> {
                        if (event.nativeKeyEvent.repeatCount == 0) onMore?.invoke()
                        true
                    }

                    else -> false
                }
            },
    ) {
        entries.forEach { entry ->
            when (entry) {
                is HeaderEntry -> item(
                    key = entry.key,
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Text(
                        text = entry.title.text(resources),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                is TileEntry -> item(key = entry.key) {
                    GridTile(
                        focused = hasFocus && entry.item.uri == effectiveFocusUri,
                        selected = selectionMode && entry.item.uri in selectedUris,
                        onClick = {
                            onFocus(entry.item.uri)
                            onActivate(entry.item)
                        },
                    ) {
                        val request = remember(entry.item.uri, tilePx, context) {
                            galleryGridTileImageRequest(context, entry.item.uri, tilePx)
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = entry.item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        MediaBadges(
                            durationMs = entry.item.durationMs,
                            favorite = entry.item.uri in favoriteUris,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A fixed decode size keeps the memory-cache entry identical across tab
 * switches, so returning to a grid can paint its thumbnails immediately.
 */
internal fun galleryGridTileImageRequest(
    context: android.content.Context,
    uri: String,
    tilePx: Int,
): ImageRequest = ImageRequest.Builder(context)
    .data(uri)
    .size(tilePx)
    .memoryCacheKey("gallery-grid:$uri:$tilePx")
    .build()

internal fun galleryGridTilePx(screenWidthPx: Int, columns: Int, gapPx: Int): Int {
    val count = columns.coerceAtLeast(1)
    return ((screenWidthPx - gapPx * (count - 1)) / count).coerceAtLeast(1)
}

private fun moveFocus(
    target: Int,
    items: List<MediaItem>,
    onFocus: (String) -> Unit,
) {
    items.getOrNull(target)?.let { onFocus(it.uri) }
}

/** Twelve grey tiles keep the first frame useful while MediaStore is read. */
@Composable
fun LoadingGrid(columns: Int, modifier: Modifier = Modifier) {
    val cols = columns.coerceAtLeast(1)
    val rows = (12 + cols - 1) / cols
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        for (r in 0 until rows) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (c in 0 until cols) {
                    val index = r * cols + c
                    if (index < 12) {
                        PlaceholderTile(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("placeholder-tile"),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
