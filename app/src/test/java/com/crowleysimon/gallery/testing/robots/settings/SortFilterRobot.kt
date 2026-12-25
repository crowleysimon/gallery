package com.crowleysimon.gallery.testing.robots.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import org.junit.rules.TestRule

/** Selection and adjustment interactions for the sort/filter picker. */
class SortFilterRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : TestRule by harness {
    private val screen = object : ScreenRobot<ComponentActivityHarness>(harness) {}

    fun show(content: @Composable () -> Unit) {
        screen.setContent(content = content)
        screen.waitForIdle()
    }

    fun <T> onIdle(action: () -> T): T = screen.runOnIdle(action)

    fun moveDown() {
        screen.keyInput(listOf(Key.DirectionDown), SORT_FILTER_LIST)
    }

    fun adjustSelectedRight() {
        screen.keyInput(listOf(Key.DirectionRight), SORT_FILTER_LIST)
    }

    fun adjustSelectedLeft() {
        screen.keyInput(listOf(Key.DirectionLeft), SORT_FILTER_LIST)
    }

    fun adjustSelectedWithOk() {
        screen.keyInput(listOf(Key.DirectionCenter), SORT_FILTER_LIST)
    }

    fun clickValueHint() {
        screen.clickTag(ADJUSTMENT_HINT)
    }

    fun pressBack() = harness.pressBack()

    fun assertRowDisplayed(text: String) =
        screen.assertTextDisplayed(text, substring = false)

    fun assertValueDisplayed(text: String) =
        screen.assertTextDisplayed(text, substring = false)

    fun assertPickerFocused() = screen.assertTagFocused(SORT_FILTER_LIST)

    fun assertAdjustmentHintExists() = screen.assertTagExists(ADJUSTMENT_HINT)

    fun assertOkHintAbsent() = screen.assertTagAbsent(OK_HINT)

    fun assertBackHintAbsent() = screen.assertTagAbsent(BACK_HINT)

    private companion object {
        const val SORT_FILTER_LIST = "sort-filter-list"
        const val ADJUSTMENT_HINT = "hint-◀▶"
        const val OK_HINT = "hint-OK"
        const val BACK_HINT = "hint-Back"
    }
}
