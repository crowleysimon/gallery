package com.crowleysimon.gallery.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.nav.RootTab

/**
 * The root tab strip: one focus target, so Left/Right switch tabs only while
 * the strip owns focus. Up reaches it from the content below; Down hands focus
 * back. Uses Material 3 Expressive connected pill-morphing shapes.
 */
@Composable
fun TabStrip(
    tabs: List<Pair<RootTab, String>>,
    selected: RootTab,
    onSelect: (RootTab) -> Unit,
    modifier: Modifier = Modifier,
    onDown: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tab-strip")
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        selectRelative(tabs, selected, -1, onSelect)
                        true
                    }

                    Key.DirectionRight -> {
                        selectRelative(tabs, selected, 1, onSelect)
                        true
                    }

                    Key.DirectionDown -> {
                        onDown?.invoke()
                        onDown != null
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onDown?.invoke()
                        onDown != null
                    }

                    else -> false
                }
            }
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        tabs.forEachIndexed { index, (tab, label) ->
            val isSelected = tab == selected
            val isFirst = index == 0
            val isLast = index == tabs.lastIndex
            val startCorner by animateDpAsState(
                targetValue = if (isSelected || isFirst) 20.dp else 6.dp,
                animationSpec = motion.fastSpatialSpec(),
                label = "tabStart",
            )
            val endCorner by animateDpAsState(
                targetValue = if (isSelected || isLast) 20.dp else 6.dp,
                animationSpec = motion.fastSpatialSpec(),
                label = "tabEnd",
            )
            val container by animateColorAsState(
                targetValue = if (isSelected) {
                    if (focused) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = motion.fastEffectsSpec(),
                label = "tabBg",
            )
            val content by animateColorAsState(
                targetValue = if (isSelected) {
                    if (focused) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = motion.fastEffectsSpec(),
                label = "tabFg",
            )
            Surface(
                color = container,
                shape = RoundedCornerShape(
                    topStart = startCorner,
                    bottomStart = startCorner,
                    topEnd = endCorner,
                    bottomEnd = endCorner,
                ),
                border = if (focused && isSelected) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab-${tab.name.lowercase()}")
                    .focusProperties { canFocus = false }
                    .semantics { this.selected = isSelected }
                    .clickable { onSelect(tab) },
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                )
            }
        }
    }
}

private fun selectRelative(
    tabs: List<Pair<RootTab, String>>,
    selected: RootTab,
    direction: Int,
    onSelect: (RootTab) -> Unit,
) {
    val index = tabs.indexOfFirst { it.first == selected }
    if (index < 0 || tabs.isEmpty()) return
    val next = (index + direction + tabs.size) % tabs.size
    onSelect(tabs[next].first)
}
