package com.crowleysimon.gallery.testing.robots.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import org.junit.rules.TestRule

/** Navigation, value adjustment, access actions, and assertions for Settings. */
class SettingsRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : TestRule by harness {
    private val screen = object : ScreenRobot<ComponentActivityHarness>(harness) {}

    fun show(content: @Composable () -> Unit) {
        screen.setContent(content = content)
        screen.waitForIdle()
    }

    fun waitForIdle() = screen.waitForIdle()

    fun <T> onIdle(action: () -> T): T = screen.runOnIdle(action)

    fun moveDown(times: Int = 1) {
        repeat(times) {
            screen.keyInput(listOf(Key.DirectionDown), SETTINGS_LIST)
        }
    }

    fun adjustSelectedRight() {
        screen.keyInput(listOf(Key.DirectionRight), SETTINGS_LIST)
    }

    fun adjustSelectedLeft() {
        screen.keyInput(listOf(Key.DirectionLeft), SETTINGS_LIST)
    }

    fun adjustSelectedWithOk() {
        screen.keyInput(listOf(Key.DirectionCenter), SETTINGS_LIST)
    }

    fun clickSelectMore() {
        screen.clickText("Select more", substring = true)
    }

    fun clickOpenAppSettings() {
        screen.clickText("Open app settings", substring = true)
    }

    fun pressBack() = harness.pressBack()

    fun assertRowDisplayed(text: String) =
        screen.assertTextDisplayed(text, substring = true)

    fun assertExactValueDisplayed(text: String) =
        screen.assertTextDisplayed(text, substring = false)

    fun assertSelectMoreAbsent() =
        screen.assertTextAbsent("Select more", substring = true)

    fun assertOpenAppSettingsAbsent() =
        screen.assertTextAbsent("Open app settings", substring = true)

    fun assertAdjustmentHintExists() = screen.assertTagExists(ADJUSTMENT_HINT)

    fun assertOkHintAbsent() = screen.assertTagAbsent(OK_HINT)

    fun assertBackHintAbsent() = screen.assertTagAbsent(BACK_HINT)

    fun assertHintBarAbsent() = screen.assertTagAbsent(HINT_BAR)

    private companion object {
        const val SETTINGS_LIST = "settings-list"
        const val ADJUSTMENT_HINT = "hint-◀▶"
        const val OK_HINT = "hint-OK"
        const val BACK_HINT = "hint-Back"
        const val HINT_BAR = "hint-bar"
    }
}
