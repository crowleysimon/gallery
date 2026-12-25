package com.crowleysimon.gallery.testing.robots.hintbar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.ui.components.ProvideHintBarStyle
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.screens.search.SearchCallbacks
import com.crowleysimon.gallery.ui.screens.search.SearchScreen
import com.crowleysimon.gallery.ui.screens.search.SearchUiState
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import org.junit.Assert.assertEquals

/** Hint text actions and the distinct clickability/focusability contracts. */
class HintBarRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun render(onOpen: () -> Unit, onSearch: () -> Unit) {
        setContent {
            GalleryTheme {
                HintBar(
                    hints = listOf(
                        Hint("OK", "Open", onClick = onOpen),
                        Hint("#", "Search", onClick = onSearch),
                    ),
                )
            }
        }
    }

    fun assertLabelsDisplayed() {
        assertTextDisplayed("Open")
        assertTextDisplayed("Search")
    }

    fun clickOpen() = clickText("Open")
    fun clickSearch() = clickText("Search")

    fun assertCannotFocusBar() = assertTagNotFocusable("hint-bar")

    fun assertCellsStayClickableWithoutTakingFocus() {
        listOf("hint-OK", "hint-#").forEach { tag ->
            assertTagClickable(tag)
            focusTag(tag)
            assertTagNotFocused(tag)
        }
    }

    fun clickOkCell() = clickTag("hint-OK")
}

/** Original unset/FULL/OFF/COMPACT style transitions and composition timing. */
class HintBarStyleRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    private var style by mutableStateOf<HintBarStyle?>(null)

    fun render() {
        setContent {
            GalleryTheme {
                ProvideHintBarStyle(style) {
                    HintBar(hints = listOf(Hint("OK", "Open", onClick = {})))
                }
            }
        }
    }

    fun setFull() = updateStyle(HintBarStyle.FULL)
    fun setOff() = updateStyle(HintBarStyle.OFF)
    fun setCompact() = updateStyle(HintBarStyle.COMPACT)

    fun assertBarExists() = assertTagExists("hint-bar")
    fun assertBarAbsent() = assertTagAbsent("hint-bar")

    private fun updateStyle(value: HintBarStyle) {
        runOnIdle { style = value }
    }
}

/** The injected-IME case, whose comparisons measure the real host and hint-bar bounds. */
class HintBarInsetRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    fun render(controller: AppController) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 96))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 240))
            .build()
        setContent(insets = insets) {
            GalleryTheme {
                SearchScreen(
                    state = SearchUiState(),
                    callbacks = SearchCallbacks(
                        onQueryChange = {},
                        onOpenResult = {},
                        onDetails = {},
                        onClose = {},
                    ),
                    controller = controller,
                )
            }
        }
    }

    fun assertHintBarPinnedToRootBottom() {
        val root = rootBounds()
        val bar = tagBounds("hint-bar")
        assertEquals("hint bar must span the app width", root.left.value, bar.left.value, 0.5f)
        assertEquals("hint bar must span the app width", root.right.value, bar.right.value, 0.5f)
        assertEquals(
            "hint bar must stay pinned to the app root while the IME inset shows",
            root.bottom.value,
            bar.bottom.value,
            0.5f,
        )
    }
}
