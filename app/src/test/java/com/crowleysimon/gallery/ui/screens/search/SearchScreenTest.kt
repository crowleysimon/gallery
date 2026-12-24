package com.crowleysimon.gallery.ui.screens.search

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val photo = galleryItem(0, name = "Beach.jpg")
    private val video = galleryItem(1, name = "Clip.mp4", type = MediaType.VIDEO)

    private var state by mutableStateOf(SearchUiState())
    private var closeCalls = 0
    private val opened = mutableListOf<MediaItem>()
    private val details = mutableListOf<MediaItem>()
    private lateinit var controller: AppController

    private fun setScreen(initial: SearchUiState = SearchUiState(), onRetry: () -> Unit = {}) {
        state = initial
        controller = AppController(Navigator())
        composeRule.setContent {
            GalleryTheme {
                SearchScreen(
                    state = state,
                    callbacks = SearchCallbacks(
                        onQueryChange = { state = state.copy(query = it) },
                        onOpenResult = { opened += it },
                        onDetails = { details += it },
                        onClose = { closeCalls++ },
                        onRetry = onRetry,
                    ),
                    controller = controller,
                    clock = clock,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun results(vararg items: MediaItem) {
        state = SearchUiState(query = "img", results = items.toList())
        composeRule.waitForIdle()
    }

    @Test
    fun theFieldTakesFocusAndTheHintsFollowItsOwner() {
        setScreen()

        composeRule.onNodeWithTag("search-field").assertIsFocused()
        composeRule.onNodeWithTag("hint-▼").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithText("Type to search").assertIsDisplayed()
    }

    @Test
    fun digitKeysTypeLiteralDigitsIncludingNineToFive() {
        setScreen()

        composeRule.onNodeWithTag("search-field").performKeyInput {
            pressKey(Key.Nine)
            pressKey(Key.T)
            pressKey(Key.O)
            pressKey(Key.Five)
        }

        composeRule.runOnIdle { assertEquals("9to5", state.query) }
        composeRule.onNodeWithText("9to5").assertIsDisplayed()
    }

    @Test
    fun heldDigitsAreConsumedWithoutRepeating() {
        setScreen()

        // performKeyInput cannot inject repeatCount, so the pure KeyRepeat test
        // owns the held-key rule; here a second press must append a second digit.
        composeRule.onNodeWithTag("search-field").performKeyInput {
            pressKey(Key.Nine)
            pressKey(Key.Nine)
        }

        composeRule.runOnIdle { assertEquals("99", state.query) }
    }

    @Test
    fun downFromTheFieldReachesTheResultsListEvenWhenItIsEmpty() {
        setScreen()

        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.onNodeWithTag("search-results").assertIsFocused()
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-▼").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertExists()
        composeRule.onNodeWithText("Field").assertIsDisplayed()
    }

    @Test
    fun upFromTheFirstResultReturnsToTheField() {
        setScreen()
        results(photo, video)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("search-results").assertIsFocused()

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.DirectionUp) }

        composeRule.onNodeWithTag("search-field").assertIsFocused()
        composeRule.onNodeWithTag("hint-▼").assertExists()
    }

    @Test
    fun okAndEnterOnTheFieldCommitToTheResults() {
        setScreen()

        composeRule.onNodeWithTag("search-field").performKeyInput {
            pressKey(Key.DirectionCenter)
        }
        composeRule.onNodeWithTag("search-results").assertIsFocused()

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.Enter) }
        composeRule.onNodeWithTag("search-results").assertIsFocused()
    }

    @Test
    fun theImeSearchActionAlsoCommitsToTheResults() {
        setScreen()

        composeRule.onNodeWithTag("search-field").performImeAction()

        composeRule.onNodeWithTag("search-results").assertIsFocused()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
    }

    @Test
    fun backClosesTheFieldWhenNoImeIsVisible() {
        setScreen()
        composeRule.onNodeWithTag("search-field").assertIsFocused()

        // Robolectric reports no IME, which is the same state a device reaches
        // after the IME has already been dismissed.
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
    }

    @Test
    fun theBackHintErasesTheDraftAndHidesOnceEmpty() {
        setScreen()
        composeRule.onNodeWithTag("search-field").performKeyInput {
            pressKey(Key.Nine)
            pressKey(Key.Eight)
        }
        composeRule.runOnIdle { assertEquals("98", state.query) }
        composeRule.onNodeWithText("Erase").assertIsDisplayed()

        composeRule.onNodeWithTag("hint-Back").performClick()
        composeRule.runOnIdle { assertEquals("9", state.query) }
        composeRule.onNodeWithTag("hint-Back").performClick()
        composeRule.runOnIdle { assertEquals("", state.query) }
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(1, closeCalls) }
    }

    @Test
    fun backFromTheResultsReturnsToTheFieldBeforeClosing() {
        setScreen()
        results(photo)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("search-results").assertIsFocused()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search-field").assertIsFocused()
        assertEquals(0, closeCalls)
    }

    @Test
    fun hardwareShortcutsAreGatedWhileTheFieldOwnsFocus() {
        setScreen()

        composeRule.runOnIdle { assertFalse(controller.hardwareShortcutsEnabled) }

        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.runOnIdle { assertTrue(controller.hardwareShortcutsEnabled) }

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.runOnIdle { assertFalse(controller.hardwareShortcutsEnabled) }
    }

    @Test
    fun numberedResultsAndCallOpenTheViewer() {
        setScreen()
        results(photo, video)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.Two) }
        composeRule.runOnIdle { assertEquals(listOf(video), opened) }

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.Call) }
        composeRule.runOnIdle { assertEquals(listOf(video, photo), opened) }
    }

    @Test
    fun okOnAResultOpensIt() {
        setScreen()
        results(photo)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.runOnIdle { assertEquals(listOf(photo), opened) }
    }

    @Test
    fun starOpensDetailsForTheSelectedResultFromKeyHardwareAndHint() {
        setScreen()
        results(photo, video)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("search-results").assertIsFocused()

        composeRule.onNodeWithTag("search-results").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(listOf(photo), details) }

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star))
        }
        assertEquals(listOf(photo, photo), details)

        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(listOf(photo, photo, photo), details) }
    }

    @Test
    fun hardwareCallOpensTheSelectedResultAndPoundStaysUnclaimed() {
        setScreen()
        results(photo)
        composeRule.onNodeWithTag("search-field").performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Call))
            assertFalse(controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Pound))
        }
        assertEquals(listOf(photo), opened)
    }

    @Test
    fun resultRowsShowNumbersNameDateAndType() {
        setScreen()
        results(photo, video)

        // FocusableRow merges its children into one semantics node, so the
        // name, date and type are asserted as contained text on the rows.
        composeRule.onNodeWithText("1 Beach.jpg", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("2 Clip.mp4", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("20 Oct 2026", substring = true).assertCountEquals(2)
        composeRule.onAllNodesWithText("Photo", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Video", substring = true).assertCountEquals(1)
    }

    @Test
    fun anUnavailableSearchOffersRetryRatherThanAnEmptyResult() {
        var retries = 0
        setScreen(SearchUiState(query = "img", unavailable = true), onRetry = { retries++ })
        composeRule.onNodeWithTag("media-unavailable").assertExists()
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun aNonBlankQueryWithNoMatchesSaysSo() {
        setScreen()
        state = SearchUiState(query = "missing")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("No matches").assertIsDisplayed()
    }

    @Test
    fun aRunningSearchShowsItsLoadingState() {
        setScreen()
        state = SearchUiState(query = "img", searching = true)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search-loading").assertExists()
    }
}
