package com.crowleysimon.gallery.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import com.crowleysimon.family.ui.components.HomeTabs
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.nav.RootTab

/**
 * Root tab strip backed by `family-ui` v2 [HomeTabs]. One focus target:
 * Left/Right switch tabs only while the strip owns focus; Up reaches it from
 * the grid/list below and Down hands focus back.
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
    val selectedIndex = tabs.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Box(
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
            },
    ) {
        HomeTabs(
            labels = tabs.map { it.second },
            selectedIndex = selectedIndex,
            onSelect = { index -> tabs.getOrNull(index)?.first?.let(onSelect) },
            focused = focused,
        )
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
