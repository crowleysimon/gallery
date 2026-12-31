package com.crowleysimon.gallery

import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.activity.AlbumsRobot
import com.crowleysimon.gallery.testing.robots.activity.DetailsRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tier 2 end-to-end MainActivity flow tests for Gallery covering Albums,
 * Viewer Details & Slideshow, Sort & filter, and Settings.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryRoutesAndViewerFlowTest : FlowTestBase() {
    private val grid by lazy { GalleryGridRobot(this) }
    private val albums by lazy { AlbumsRobot(this) }
    private val viewer by lazy { ViewerRobot(this) }
    private val actions by lazy { MediaActionsRobot(this) }
    private val details by lazy { DetailsRobot(this) }

    @Test
    fun albumsTabOpensAnAlbumAndBackReturnsToAlbums() {
        grid.awaitItems(8)

        // Move focus to TabStrip (Up from grid) and switch to Albums tab.
        albums.openFromGrid()
        albums.awaitAlbum("Camera")

        // Enter the grid/list and open the first album.
        albums.openFirstAlbum()
        albums.awaitAlbum("Camera")

        albums.close()
        albums.awaitAlbum("Camera")
    }

    @Test
    fun viewerActionsOpensDetailsAndBackReturnsToViewer() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        viewer.openActions()
        actions.awaitOpen()
        actions.openDetailsFromViewerWithClick()
        details.awaitTitle()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("alpaca.jpg").fetchSemanticsNodes().size == 2
        }

        details.close()
        viewer.awaitItem("alpaca.jpg")
    }

    @Test
    fun viewerSlideshowStartsOnCallAndStopsOnBack() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        // Call starts slideshow ("Slideshow" hint replaced by "Next").
        viewer.awaitHint("Slideshow")
        viewer.startSlideshow()
        viewer.awaitHintGone("Slideshow")

        // Back stops slideshow while keeping the viewer open.
        viewer.stopSlideshowWithBack()
        viewer.awaitHint("Slideshow")
        viewer.awaitItem("alpaca.jpg")
    }

    @Test
    fun gridActionsOpensSortFilterAndSettings() {
        grid.awaitItems(8)

        grid.openActions()
        actions.awaitOpen()
        actions.awaitOption("8 Settings")
        actions.openSettings()
        actions.close()
        grid.awaitItems(8)

        grid.openActions()
        actions.awaitOpen()
        actions.awaitOption("7 Sort & filter")
        actions.openSortAndFilter()
        actions.close()
        grid.awaitItems(8)
    }
}
