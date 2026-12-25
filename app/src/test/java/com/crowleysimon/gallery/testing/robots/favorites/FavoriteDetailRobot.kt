package com.crowleysimon.gallery.testing.robots.favorites

import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.screens.details.DetailRow
import com.crowleysimon.gallery.ui.screens.details.DetailsScreen
import com.crowleysimon.gallery.ui.screens.details.DetailsUiState
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.rules.TestRule

/** Owns read-only favorite Details rows, focus and native scrolling mechanics. */
class FavoriteDetailRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    fun show(rows: List<DetailRow>, onClose: () -> Unit) {
        setContent {
            GalleryTheme {
                DetailsScreen(
                    state = DetailsUiState(loading = false, title = "Beach.jpg", rows = rows),
                    onClose = onClose,
                )
            }
        }
        waitForIdle()
    }

    fun assertScreenFocused() = assertTagFocused(DETAILS_SCREEN)

    fun assertDetailDisplayed(value: String) = assertTextDisplayed(value)

    fun assertDetailNotDisplayed(value: String) = assertTextNotDisplayed(value)

    fun assertTextOccurrences(text: String, expected: Int) {
        assertEquals(expected, textCount(text, substring = true))
    }

    fun assertNoOkAction() {
        assertTagAbsent("hint-OK")
        assertTagAbsent("hint-bar")
    }

    fun scrollDown(times: Int) = repeat(times) {
        keyInput(listOf(Key.DirectionDown), DETAILS_SCREEN)
    }

    fun scrollUp(times: Int) = repeat(times) {
        keyInput(listOf(Key.DirectionUp), DETAILS_SCREEN)
    }

    fun back() = harness.pressBack()
}

private const val DETAILS_SCREEN = "details-screen"
