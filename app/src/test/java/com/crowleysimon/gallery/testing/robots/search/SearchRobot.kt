package com.crowleysimon.gallery.testing.robots.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule

/** Compose interactions for both the isolated search screen and its route. */
class SearchRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : TestRule by harness {
    private val screen = object : ScreenRobot<ComponentActivityHarness>(harness) {}

    fun show(content: @Composable () -> Unit) {
        screen.setContent(content = content)
        screen.waitForIdle()
    }

    fun waitForIdle() = screen.waitForIdle()

    fun <T> onIdle(action: () -> T): T = screen.runOnIdle(action)

    fun enterNineToFive() {
        screen.keyInput(listOf(Key.Nine, Key.T, Key.O, Key.Five), SEARCH_FIELD)
    }

    fun enterNineTwice() {
        // A second native press must append a second digit, not model a held key.
        screen.keyInput(listOf(Key.Nine, Key.Nine), SEARCH_FIELD)
    }

    fun enterNineEightDraft() {
        screen.keyInput(listOf(Key.Nine, Key.Eight), SEARCH_FIELD)
    }

    fun moveFromFieldToResults() {
        screen.keyInput(listOf(Key.DirectionDown), SEARCH_FIELD)
    }

    fun moveFromResultsToField() {
        screen.keyInput(listOf(Key.DirectionUp), SEARCH_RESULTS)
    }

    fun confirmFieldWithOk() {
        screen.keyInput(listOf(Key.DirectionCenter), SEARCH_FIELD)
    }

    fun confirmFieldWithEnter() {
        screen.keyInput(listOf(Key.Enter), SEARCH_FIELD)
    }

    fun submitSearchWithIme() {
        screen.submitText(SEARCH_FIELD)
    }

    fun openSecondResultWithNumberKey() {
        screen.keyInput(listOf(Key.Two), SEARCH_RESULTS)
    }

    fun openSelectedResultWithCallKey() {
        screen.keyInput(listOf(Key.Call), SEARCH_RESULTS)
    }

    fun openSelectedResultWithOk() {
        screen.keyInput(listOf(Key.DirectionCenter), SEARCH_RESULTS)
    }

    fun openSelectedResultDetailsWithStar() {
        screen.keyInput(listOf(Key.Multiply), SEARCH_RESULTS)
    }

    fun clickEraseDraftHint() {
        screen.clickTag(BACK_HINT)
    }

    fun clickDetailsHint() {
        screen.clickTag(DETAILS_HINT)
    }

    fun clickRetry() {
        screen.clickText("Retry", substring = false)
    }

    fun pressBack() = harness.pressBack()

    fun assertHardwareStarHandled(controller: AppController) {
        screen.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Star))
        }
    }

    fun assertHardwareCallHandledAndPoundIgnored(controller: AppController) {
        screen.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Call))
            assertFalse(controller.handleKey(HardwareKey.Pound))
        }
    }

    fun assertHardwareShortcutsEnabled(controller: AppController) {
        screen.runOnIdle { assertTrue(controller.hardwareShortcutsEnabled) }
    }

    fun assertHardwareShortcutsDisabled(controller: AppController) {
        screen.runOnIdle { assertFalse(controller.hardwareShortcutsEnabled) }
    }

    fun assertFieldFocused() = screen.assertTagFocused(SEARCH_FIELD)

    fun assertResultsFocused() = screen.assertTagFocused(SEARCH_RESULTS)

    /** Preserves the original hasSetTextAction assertion, not a focusability check. */
    fun assertTextFieldNotFocused() = screen.assertTextFieldNotFocused()

    fun assertPlaceholderDisplayed() =
        screen.assertTextDisplayed("Type to search", substring = false)

    fun assertQueryDisplayed(query: String) =
        screen.assertTextDisplayed(query, substring = false)

    fun assertFieldHintTextDisplayed() =
        screen.assertTextDisplayed("Field", substring = false)

    fun assertEraseDraftDisplayed() =
        screen.assertTextDisplayed("Erase", substring = false)

    fun assertNoMatchesDisplayed() =
        screen.assertTextDisplayed("No matches", substring = false)

    fun assertDownHintExists() = screen.assertTagExists(DOWN_HINT)

    fun assertDownHintAbsent() = screen.assertTagAbsent(DOWN_HINT)

    fun assertBackHintExists() = screen.assertTagExists(BACK_HINT)

    fun assertBackHintAbsent() = screen.assertTagAbsent(BACK_HINT)

    fun assertOkHintAbsent() = screen.assertTagAbsent(OK_HINT)

    fun assertDetailsHintExists() = screen.assertTagExists(DETAILS_HINT)

    fun assertMediaUnavailableExists() = screen.assertTagExists("media-unavailable")

    fun assertLoadingExists() = screen.assertTagExists("search-loading")

    fun assertResultRowDisplayed(rowText: String) =
        screen.assertTextDisplayed(rowText, substring = true)

    fun assertResultMetadataCount(text: String, expected: Int) {
        assertEquals(expected, screen.textCount(text, substring = true))
    }

    private companion object {
        const val SEARCH_FIELD = "search-field"
        const val SEARCH_RESULTS = "search-results"
        const val DOWN_HINT = "hint-▼"
        const val BACK_HINT = "hint-Back"
        const val OK_HINT = "hint-OK"
        const val DETAILS_HINT = "hint-*"
    }
}
