package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.FlowTestLibrary
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 end-to-end tests for the Viewer: zoom/pan/fit, viewer actions menu
 * (rotate, favorite toggle, delete approved/denied, Back dismissal), video
 * playback & transport (autoplay from grid Call, play/pause, repeat guard,
 * seek, item navigation), and grid Call slideshow entry/exit.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class ViewerInteractionFlowTest : FlowTestBase() {

    // -------------------------------------------------------------- zoom & pan

    @Test
    fun zoomInShowsPanAndFitHintsAndOkResetsToFit() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        // Origin: Photos grid (never renders "alpaca.jpg" or "Zoom" hint).
        awaitText("alpaca.jpg")
        awaitText(str(R.string.viewer_hint_zoom))

        // Up on an unzoomed photo enters zoom mode.
        key(KeyEvent.KEYCODE_DPAD_UP)
        awaitText(str(R.string.viewer_hint_fit))
        awaitText(str(R.string.viewer_hint_pan))
        awaitNoText(str(R.string.viewer_hint_zoom))

        // Panning stays on the same photo before reaching the edge.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("alpaca.jpg")
        awaitText(str(R.string.viewer_hint_fit))

        // OK while zoomed resets to fit instead of toggling chrome.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText(str(R.string.viewer_hint_zoom))
        awaitNoText(str(R.string.viewer_hint_fit))
        awaitText("alpaca.jpg")
    }

    // ----------------------------------------------------- viewer actions menu

    @Test
    fun viewerActionsMenuRotatesFavoritesAndDismissesOnBackWithoutClosingViewer() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        // `*` opens the in-composition ViewerActionsMenu overlay.
        key(KeyEvent.KEYCODE_STAR)
        // Origin: Viewer (never renders "6 Rotate").
        awaitText("6 Rotate")
        awaitText("1 Favorite")

        // Back dismisses the actions overlay without leaving the viewer.
        pressBack()
        awaitNoText("6 Rotate")
        awaitText("alpaca.jpg")

        // Rotate via digit shortcut 6 closes the menu and keeps the photo open.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("6 Rotate")
        key(KeyEvent.KEYCODE_6)
        awaitNoText("6 Rotate")
        awaitText("alpaca.jpg")

        // Favorite via digit shortcut 1 persists to Room and flips label on reopen.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("1 Favorite")
        key(KeyEvent.KEYCODE_1)
        awaitNoText("1 Favorite")
        composeRule.waitUntil(5_000) { favoriteCount() == 1 }
        assertTrue(runBlocking { favoriteDao.contains(itemUri(0)) })

        key(KeyEvent.KEYCODE_STAR)
        awaitText("1 Unfavorite")
        key(KeyEvent.KEYCODE_1)
        awaitNoText("1 Unfavorite")
        composeRule.waitUntil(5_000) { favoriteCount() == 0 }
        assertFalse(runBlocking { favoriteDao.contains(itemUri(0)) })
    }

    @Test
    fun viewerActionsDeleteApprovedAdvancesToNextPhoto() {
        awaitCount(8)
        val deleteResults = recordDeleteResults()
        val deleted = itemUri(0)

        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        key(KeyEvent.KEYCODE_STAR)
        awaitText("3 Delete")
        key(KeyEvent.KEYCODE_3)
        awaitDeleteConsentLaunched()

        assertEquals(listOf(deleted), mediaDeleter.requests.last())
        mediaSource.remove(deleted)
        respondToDeleteConsent(approved = true)

        composeRule.waitUntil(5_000) {
            deleteResults.any { it is DeleteResult.Deleted && deleted in it.uris }
        }
        // Viewer advances to the next item rather than closing.
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")

        pressBack()
        awaitCount(7)
    }

    @Test
    fun viewerActionsDeleteDeniedKeepsCurrentPhotoAndShowsMessage() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        key(KeyEvent.KEYCODE_STAR)
        awaitText("3 Delete")
        key(KeyEvent.KEYCODE_3)
        awaitDeleteConsentLaunched()
        respondToDeleteConsent(approved = false)

        awaitText(str(R.string.delete_denied))
        awaitText("alpaca.jpg")
    }

    // ------------------------------------------------------- grid Call & slideshow

    @Test
    fun gridCallOnPhotoStartsSlideshowStepsSlidesAndOkStops() {
        awaitCount(8)

        // Call on a photo tile opens the viewer with slideshow already active.
        key(KeyEvent.KEYCODE_CALL)
        // Origin: Photos grid (never renders "Next" or "Stop" viewer hints).
        awaitText(str(R.string.viewer_hint_next))
        composeRule.waitUntilAtLeastOneExists(hasText(str(R.string.viewer_hint_stop)), 5_000)
        awaitNoText(str(R.string.viewer_hint_slideshow))

        // Right advances to the next slide while keeping slideshow running.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.viewer_hint_next))

        // OK stops the slideshow and reveals chrome on the current photo (banana.jpg).
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("banana.jpg")
        awaitText(str(R.string.viewer_hint_slideshow))
        awaitNoText(str(R.string.viewer_hint_next))
    }

    // -------------------------------------------------------- video transport

    @Test
    fun gridCallOnVideoAutoplaysSeeksTogglesPlayPauseWithRepeatGuardAndNavigatesItems() {
        awaitCount(8)
        // Default 3-column grid: index 0=alpaca, 1=banana, 2=cactus,
        // 3=dolphin, 4=eagle, 5=flamingo.mp4.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)

        // Call on a video opens the viewer and starts playback immediately.
        key(KeyEvent.KEYCODE_CALL)
        // Origin: Photos grid (never renders "flamingo.mp4" as text or "10 s" seek hint).
        awaitText("flamingo.mp4")
        awaitText(str(R.string.viewer_hint_seek))
        awaitText(str(R.string.viewer_hint_pause))

        val player = FlowTestLibrary.videoPlayers.latest
        assertNotNull("video player must be created for video item", player)
        assertEquals(itemUri(5), player!!.mediaUri)
        assertTrue(player.state.value.isPlaying)

        // Held OK toggles play/pause once (repeat is swallowed by isInitialPress).
        burst(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 2)
        awaitText(str(R.string.viewer_hint_play))
        assertFalse(player.state.value.isPlaying)

        // Call resumes playback.
        key(KeyEvent.KEYCODE_CALL)
        awaitText(str(R.string.viewer_hint_pause))
        assertTrue(player.state.value.isPlaying)

        // Right/Left seek forward and backward by 10 s.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue(player.calls.contains("seekBy:10000"))
        assertTrue(player.calls.contains("seekBy:-10000"))

        // Down on a video pages to the next item (giraffe.jpg), Up returns to video.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitText("giraffe.jpg")
        awaitNoText("flamingo.mp4")
        composeRule.onNodeWithTag("viewer-image").assertExists()

        key(KeyEvent.KEYCODE_DPAD_LEFT)
        awaitText("flamingo.mp4")
        awaitText(str(R.string.viewer_hint_seek))
    }
}
