package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.gallery.testing.FlowTestBase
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

    @Test
    fun albumsTabOpensAnAlbumAndBackReturnsToAlbums() {
        awaitCount(8)

        // Move focus to TabStrip (Up from grid) and switch to Albums tab.
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("Camera")

        // Enter the grid/list and open the first album.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("Camera")

        pressBack()
        awaitText("Camera")
    }

    @Test
    fun viewerActionsOpensDetailsAndBackReturnsToViewer() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        key(KeyEvent.KEYCODE_STAR)
        awaitText("Actions")
        composeRule.onNodeWithText("Details", substring = true).performClick()
        awaitText("Details")
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("alpaca.jpg").fetchSemanticsNodes().size == 2
        }

        pressBack()
        awaitText("alpaca.jpg")
    }

    @Test
    fun viewerSlideshowStartsOnCallAndStopsOnBack() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        // Call starts slideshow ("Slideshow" hint replaced by "Next").
        awaitText("Slideshow")
        key(KeyEvent.KEYCODE_CALL)
        awaitNoText("Slideshow")

        // Back stops slideshow while keeping the viewer open.
        pressBack()
        awaitText("Slideshow")
        awaitText("alpaca.jpg")
    }

    @Test
    fun gridActionsOpensSortFilterAndSettings() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_STAR)
        awaitText("Actions")
        awaitText("8 Settings")
        key(KeyEvent.KEYCODE_8)
        awaitText("Settings")
        pressBack()
        awaitCount(8)

        key(KeyEvent.KEYCODE_STAR)
        awaitText("Actions")
        awaitText("7 Sort & filter")
        key(KeyEvent.KEYCODE_7)
        awaitText("Sort & filter")
        pressBack()
        awaitCount(8)
    }
}
