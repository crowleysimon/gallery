package com.crowleysimon.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.theme.FamilyTheme

/**
 * One square grid cell. The tile is tappable but deliberately not a focus
 * target: the grid container owns focus so D-pad movement is one row-major
 * index, not a search through compose focus nodes.
 */
@Composable
fun GridTile(
    focused: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = FamilyTheme.colors
    val shape = RoundedCornerShape(6.dp)
    val innerShape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(if (focused) colors.focusFill else colors.surfaceSubtle)
            .then(
                if (focused) {
                    Modifier
                        .border(width = 2.dp, color = colors.accent, shape = shape)
                        .padding(2.dp)
                        .border(width = 1.dp, color = colors.surfaceElevated, shape = innerShape)
                        .clip(innerShape)
                } else {
                    Modifier
                },
            )
            .focusProperties { canFocus = false }
            .clickable(onClick = onClick),
    ) {
        content()
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.accent.copy(alpha = 0.35f))
                    .testTag("tile-selected"),
            )
        }
    }
}

/** Grey placeholder used while the first library page is loading. */
@Composable
fun PlaceholderTile(modifier: Modifier = Modifier) {
    GridTile(
        focused = false,
        selected = false,
        onClick = {},
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FamilyTheme.colors.surfaceMuted),
        )
    }
}
