package com.crowleysimon.gallery.ui.screens.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.Formatters

/**
 * The viewer's family-style video strip: position/duration, a thin progress
 * line, and the play state icon above the tappable hint slot. Deliberately no
 * Media3 controller; the D-pad and hint bar are the whole transport.
 */
@Composable
fun VideoTransport(
    state: VideoPlayerState,
    hintBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = state.durationMs.coerceAtLeast(0L)
    val progress = if (duration > 0L) {
        (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val playingDescription = stringResource(
        if (state.playWhenReady && !state.ended) R.string.video_pause else R.string.video_play,
    )
    val positionText = stringResource(
        R.string.video_position,
        Formatters.duration(state.positionMs),
        Formatters.duration(state.durationMs),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("video-transport"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = positionText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("video-position"),
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (state.playWhenReady && !state.ended) {
                        FamilyIcons.Pause
                    } else {
                        FamilyIcons.Play
                    },
                    contentDescription = playingDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        hintBar()
    }
}
