package com.crowleysimon.gallery.ui.screens.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import java.time.Clock

/**
 * White viewer header over a scrim. [com.crowleysimon.gallery.ui.components.ScreenHeader]
 * is hard-wired to the theme's on-surface colour, which disappears over a
 * bright photo, so the viewer owns its header instead.
 */
@Composable
internal fun ViewerHeader(
    item: MediaItem,
    clock: Clock,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                ),
            )
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("viewer-chrome"),
    ) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.timelineAtEpochSec > 0L) {
            Text(
                text = Formatters.date(item.timelineAtEpochSec, clock),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }
    }
}

/**
 * Contextual, tappable hints. The bar stays visible while a slideshow runs even
 * though the photo chrome (header) hides, so `Call Stop` is always honest.
 */
@Composable
internal fun ViewerHintBar(
    slideshow: Boolean,
    zoomed: Boolean,
    callbacks: ViewerCallbacks,
    onPanTap: () -> Unit,
    modifier: Modifier = Modifier,
    video: Boolean = false,
    videoPlaying: Boolean = false,
    showMore: Boolean = false,
    onMore: () -> Unit = {},
    isExternal: Boolean = false,
) {
    val more = if (showMore) {
        Softkey(
            key = "*",
            label = stringResource(R.string.hint_more),
            onClick = onMore,
        )
    } else {
        null
    }
    val slideshowSoftkey = if (!isExternal) {
        Softkey(
            key = "Call",
            label = stringResource(R.string.viewer_hint_slideshow),
            onClick = callbacks.toggleSlideshow,
        )
    } else {
        null
    }
    val searchSoftkey = Softkey(
        key = "#",
        label = stringResource(R.string.title_search),
        onClick = callbacks.onSearch,
    )
    when {
        video -> SoftkeyBar(
            left = Softkey(
                key = "OK",
                label = stringResource(
                    if (videoPlaying) R.string.viewer_hint_pause else R.string.viewer_hint_play,
                ),
                onClick = callbacks.togglePlayPause,
            ),
            center = more,
            right = searchSoftkey,
            modifier = modifier,
        )

        slideshow -> SoftkeyBar(
            left = Softkey(
                key = "Call",
                label = stringResource(R.string.viewer_hint_stop),
                onClick = callbacks.toggleSlideshow,
            ),
            center = Softkey(
                key = "←→",
                label = stringResource(R.string.viewer_hint_next),
                onClick = callbacks.next,
            ),
            right = Softkey(
                key = "Back",
                label = stringResource(R.string.viewer_hint_stop),
                onClick = callbacks.onAnyKey,
            ),
            modifier = modifier,
        )

        zoomed -> SoftkeyBar(
            left = slideshowSoftkey,
            center = Softkey(
                key = "OK",
                label = stringResource(R.string.viewer_hint_fit),
                onClick = callbacks.toggleZoom,
            ),
            right = more ?: searchSoftkey,
            modifier = modifier,
        )

        else -> SoftkeyBar(
            left = slideshowSoftkey,
            center = more,
            right = searchSoftkey,
            modifier = modifier,
        )
    }
}
