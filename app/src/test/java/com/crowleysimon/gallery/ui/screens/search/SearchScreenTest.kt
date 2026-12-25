package com.crowleysimon.gallery.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.search.SearchRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchScreenTest {
    @get:Rule
    val robot = SearchRobot()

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
        robot.show {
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
    }

    private fun results(vararg items: MediaItem) {
        state = SearchUiState(query = "img", results = items.toList())
        robot.waitForIdle()
    }

    @Test
    fun theFieldTakesFocusAndTheHintsFollowItsOwner() {
        setScreen()

        robot.assertFieldFocused()
        robot.assertDownHintExists()
        robot.assertBackHintAbsent()
        robot.assertOkHintAbsent()
        robot.assertPlaceholderDisplayed()
    }

    @Test
    fun digitKeysTypeLiteralDigitsIncludingNineToFive() {
        setScreen()

        robot.enterNineToFive()

        robot.onIdle { assertEquals("9to5", state.query) }
        robot.assertQueryDisplayed("9to5")
    }

    @Test
    fun heldDigitsAreConsumedWithoutRepeating() {
        setScreen()

        // Native key injection cannot supply repeatCount, so the pure KeyRepeat test
        // owns the held-key rule; here a second press must append a second digit.
        robot.enterNineTwice()

        robot.onIdle { assertEquals("99", state.query) }
    }

    @Test
    fun downFromTheFieldReachesTheResultsListEvenWhenItIsEmpty() {
        setScreen()

        robot.moveFromFieldToResults()

        robot.assertResultsFocused()
        robot.assertTextFieldNotFocused()
        robot.assertOkHintAbsent()
        robot.assertDownHintAbsent()
        robot.assertBackHintExists()
        robot.assertFieldHintTextDisplayed()
    }

    @Test
    fun upFromTheFirstResultReturnsToTheField() {
        setScreen()
        results(photo, video)
        robot.moveFromFieldToResults()
        robot.assertResultsFocused()

        robot.moveFromResultsToField()

        robot.assertFieldFocused()
        robot.assertDownHintExists()
    }

    @Test
    fun okAndEnterOnTheFieldCommitToTheResults() {
        setScreen()

        robot.confirmFieldWithOk()
        robot.assertResultsFocused()

        robot.moveFromResultsToField()
        robot.confirmFieldWithEnter()
        robot.assertResultsFocused()
    }

    @Test
    fun theImeSearchActionAlsoCommitsToTheResults() {
        setScreen()

        robot.submitSearchWithIme()

        robot.assertResultsFocused()
        robot.assertOkHintAbsent()
    }

    @Test
    fun backClosesTheFieldWhenNoImeIsVisible() {
        setScreen()
        robot.assertFieldFocused()

        // Robolectric reports no IME, which is the same state a device reaches
        // after the IME has already been dismissed.
        robot.pressBack()
        assertEquals(1, closeCalls)
    }

    @Test
    fun theBackHintErasesTheDraftAndHidesOnceEmpty() {
        setScreen()
        robot.enterNineEightDraft()
        robot.onIdle { assertEquals("98", state.query) }
        robot.assertEraseDraftDisplayed()

        robot.clickEraseDraftHint()
        robot.onIdle { assertEquals("9", state.query) }
        robot.clickEraseDraftHint()
        robot.onIdle { assertEquals("", state.query) }
        robot.assertBackHintAbsent()
        robot.pressBack()
        robot.onIdle { assertEquals(1, closeCalls) }
    }

    @Test
    fun backFromTheResultsReturnsToTheFieldBeforeClosing() {
        setScreen()
        results(photo)
        robot.moveFromFieldToResults()
        robot.assertResultsFocused()

        robot.pressBack()

        robot.assertFieldFocused()
        assertEquals(0, closeCalls)
    }

    @Test
    fun hardwareShortcutsAreGatedWhileTheFieldOwnsFocus() {
        setScreen()

        robot.assertHardwareShortcutsDisabled(controller)

        robot.moveFromFieldToResults()
        robot.assertHardwareShortcutsEnabled(controller)

        robot.moveFromResultsToField()
        robot.assertHardwareShortcutsDisabled(controller)
    }

    @Test
    fun numberedResultsAndCallOpenTheViewer() {
        setScreen()
        results(photo, video)
        robot.moveFromFieldToResults()

        robot.openSecondResultWithNumberKey()
        robot.onIdle { assertEquals(listOf(video), opened) }

        robot.moveFromResultsToField()
        robot.openSelectedResultWithCallKey()
        robot.onIdle { assertEquals(listOf(video, photo), opened) }
    }

    @Test
    fun okOnAResultOpensIt() {
        setScreen()
        results(photo)
        robot.moveFromFieldToResults()

        robot.openSelectedResultWithOk()

        robot.onIdle { assertEquals(listOf(photo), opened) }
    }

    @Test
    fun starOpensDetailsForTheSelectedResultFromKeyHardwareAndHint() {
        setScreen()
        results(photo, video)
        robot.moveFromFieldToResults()
        robot.assertResultsFocused()

        robot.openSelectedResultDetailsWithStar()
        robot.onIdle { assertEquals(listOf(photo), details) }

        robot.assertHardwareStarHandled(controller)
        assertEquals(listOf(photo, photo), details)

        robot.assertDetailsHintExists()
        robot.clickDetailsHint()
        robot.onIdle { assertEquals(listOf(photo, photo, photo), details) }
    }

    @Test
    fun hardwareCallOpensTheSelectedResultAndPoundStaysUnclaimed() {
        setScreen()
        results(photo)
        robot.moveFromFieldToResults()

        robot.assertHardwareCallHandledAndPoundIgnored(controller)
        assertEquals(listOf(photo), opened)
    }

    @Test
    fun resultRowsShowNumbersNameDateAndType() {
        setScreen()
        results(photo, video)

        // FocusableRow merges its children into one semantics node, so the
        // name, date and type are asserted as contained text on the rows.
        robot.assertResultRowDisplayed("1 Beach.jpg")
        robot.assertResultRowDisplayed("2 Clip.mp4")
        robot.assertResultMetadataCount("20 Oct 2026", expected = 2)
        robot.assertResultMetadataCount("Photo", expected = 1)
        robot.assertResultMetadataCount("Video", expected = 1)
    }

    @Test
    fun anUnavailableSearchOffersRetryRatherThanAnEmptyResult() {
        var retries = 0
        setScreen(SearchUiState(query = "img", unavailable = true), onRetry = { retries++ })
        robot.assertMediaUnavailableExists()
        robot.clickRetry()
        assertEquals(1, retries)
    }

    @Test
    fun aNonBlankQueryWithNoMatchesSaysSo() {
        setScreen()
        state = SearchUiState(query = "missing")
        robot.waitForIdle()

        robot.assertNoMatchesDisplayed()
    }

    @Test
    fun aRunningSearchShowsItsLoadingState() {
        setScreen()
        state = SearchUiState(query = "img", searching = true)
        robot.waitForIdle()

        robot.assertLoadingExists()
    }
}
