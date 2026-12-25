package com.crowleysimon.gallery

import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.FlowTestLibrary
import com.crowleysimon.gallery.testing.robots.activity.FavoritesRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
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
    private val grid by lazy { GalleryGridRobot(composeRule, this) }
    private val viewer by lazy { ViewerRobot(composeRule, this) }
    private val favorites by lazy { FavoritesRobot(composeRule, this) }
    private val actions by lazy { MediaActionsRobot(composeRule, this) }

    // -------------------------------------------------------------- zoom & pan

    @Test
    fun zoomInShowsPanAndFitHintsAndOkResetsToFit() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        // Origin: Photos grid (never renders "alpaca.jpg" or "Zoom" hint).
        viewer.awaitItem("alpaca.jpg")
        viewer.awaitHint(str(R.string.viewer_hint_zoom))

        // Up on an unzoomed photo enters zoom mode.
        viewer.zoomIn()
        viewer.awaitHint(str(R.string.viewer_hint_fit))
        viewer.awaitHint(str(R.string.viewer_hint_pan))
        viewer.awaitHintGone(str(R.string.viewer_hint_zoom))

        // Panning stays on the same photo before reaching the edge.
        viewer.panRight()
        viewer.awaitItem("alpaca.jpg")
        viewer.awaitHint(str(R.string.viewer_hint_fit))

        // OK while zoomed resets to fit instead of toggling chrome.
        viewer.resetToFit()
        viewer.awaitHint(str(R.string.viewer_hint_zoom))
        viewer.awaitHintGone(str(R.string.viewer_hint_fit))
        viewer.awaitItem("alpaca.jpg")
    }

    // ----------------------------------------------------- viewer actions menu

    @Test
    fun viewerActionsMenuRotatesFavoritesAndDismissesOnBackWithoutClosingViewer() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        // `*` opens the in-composition ViewerActionsMenu overlay.
        viewer.openActions()
        // Origin: Viewer (never renders "6 Rotate").
        actions.awaitOption("6 Rotate")
        actions.awaitOption("1 Favorite")

        // Back dismisses the actions overlay without leaving the viewer.
        actions.dismiss()
        actions.awaitOptionGone("6 Rotate")
        viewer.awaitItem("alpaca.jpg")

        // Rotate via digit shortcut 6 closes the menu and keeps the photo open.
        viewer.openActions()
        actions.awaitOption("6 Rotate")
        actions.rotateViewer()
        actions.awaitOptionGone("6 Rotate")
        viewer.awaitItem("alpaca.jpg")

        // Favorite via digit shortcut 1 persists to Room and flips label on reopen.
        viewer.openActions()
        actions.awaitOption("1 Favorite")
        actions.toggleViewerFavorite()
        actions.awaitOptionGone("1 Favorite")
        favorites.awaitStoredCount(1, ::favoriteCount)
        assertTrue(runBlocking { favoriteDao.contains(itemUri(0)) })

        viewer.openActions()
        actions.awaitOption("1 Unfavorite")
        actions.toggleViewerFavorite()
        actions.awaitOptionGone("1 Unfavorite")
        favorites.awaitStoredCount(0, ::favoriteCount)
        assertFalse(runBlocking { favoriteDao.contains(itemUri(0)) })
    }

    @Test
    fun viewerActionsDeleteApprovedAdvancesToNextPhoto() {
        grid.awaitItems(8)
        val deleteResults = recordDeleteResults()
        val deleted = itemUri(0)

        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        viewer.openActions()
        actions.awaitOption("3 Delete")
        actions.requestViewerDelete()

        assertEquals(listOf(deleted), mediaDeleter.requests.last())
        mediaSource.remove(deleted)
        respondToDeleteConsent(approved = true)

        actions.awaitResult(deleteResults) {
            it is DeleteResult.Deleted && deleted in it.uris
        }
        // Viewer advances to the next item rather than closing.
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")

        viewer.close()
        grid.awaitItems(7)
    }

    @Test
    fun viewerActionsDeleteDeniedKeepsCurrentPhotoAndShowsMessage() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        viewer.openActions()
        actions.awaitOption("3 Delete")
        actions.requestViewerDelete()
        respondToDeleteConsent(approved = false)

        viewer.awaitMessage(str(R.string.delete_denied))
        viewer.awaitItem("alpaca.jpg")
    }

    // ------------------------------------------------------- grid Call & slideshow

    @Test
    fun gridCallOnPhotoStartsSlideshowStepsSlidesAndOkStops() {
        grid.awaitItems(8)

        // Call on a photo tile opens the viewer with slideshow already active.
        grid.openFocusedWithCall()
        // Origin: Photos grid (never renders "Next" or "Stop" viewer hints).
        viewer.awaitHint(str(R.string.viewer_hint_next))
        viewer.awaitStopHint(str(R.string.viewer_hint_stop))
        viewer.awaitHintGone(str(R.string.viewer_hint_slideshow))

        // Right advances to the next slide while keeping slideshow running.
        viewer.pageRight()
        viewer.awaitHint(str(R.string.viewer_hint_next))

        // OK stops the slideshow and reveals chrome on the current photo (banana.jpg).
        viewer.stopSlideshowWithOk()
        viewer.awaitItem("banana.jpg")
        viewer.awaitHint(str(R.string.viewer_hint_slideshow))
        viewer.awaitHintGone(str(R.string.viewer_hint_next))
    }

    // -------------------------------------------------------- video transport

    @Test
    fun gridCallOnVideoAutoplaysSeeksTogglesPlayPauseWithRepeatGuardAndNavigatesItems() {
        grid.awaitItems(8)
        // Default 3-column grid: index 0=alpaca, 1=banana, 2=cactus,
        // 3=dolphin, 4=eagle, 5=flamingo.mp4.
        grid.moveDown()
        grid.moveRight()
        grid.moveRight()

        // Call on a video opens the viewer and starts playback immediately.
        grid.openFocusedWithCall()
        // Origin: Photos grid (never renders "flamingo.mp4" as text or "10 s" seek hint).
        viewer.awaitItem("flamingo.mp4")
        viewer.awaitHint(str(R.string.viewer_hint_seek))
        viewer.awaitHint(str(R.string.viewer_hint_pause))

        val player = FlowTestLibrary.videoPlayers.latest
        assertNotNull("video player must be created for video item", player)
        assertEquals(itemUri(5), player!!.mediaUri)
        assertTrue(player.state.value.isPlaying)

        // Held OK toggles play/pause once (repeat is swallowed by isInitialPress).
        viewer.burstTogglePlayback(repeats = 2)
        viewer.awaitHint(str(R.string.viewer_hint_play))
        assertFalse(player.state.value.isPlaying)

        // Call resumes playback.
        viewer.resumeVideoWithCall()
        viewer.awaitHint(str(R.string.viewer_hint_pause))
        assertTrue(player.state.value.isPlaying)

        // Right/Left seek forward and backward by 10 s.
        viewer.seekForward()
        viewer.seekBackward()
        assertTrue(player.calls.contains("seekBy:10000"))
        assertTrue(player.calls.contains("seekBy:-10000"))

        // Down on a video pages to the next item (giraffe.jpg), Left returns to video.
        viewer.pageDown()
        viewer.awaitItem("giraffe.jpg")
        viewer.awaitItemGone("flamingo.mp4")
        viewer.assertImagePresent()

        viewer.pageLeft()
        viewer.awaitItem("flamingo.mp4")
        viewer.awaitHint(str(R.string.viewer_hint_seek))
    }
}
