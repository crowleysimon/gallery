package com.crowleysimon.gallery.testing.robots.activity

import android.view.KeyEvent
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.GalleryComposeRule

class MediaActionsRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitOpen() = awaitText("Actions")

    fun awaitOption(label: String) = awaitText(label)

    fun awaitOptionGone(label: String) = awaitNoText(label)

    fun favoriteFocusedItem() = press(KeyEvent.KEYCODE_2)

    fun rotateViewer() = press(KeyEvent.KEYCODE_6)

    fun toggleViewerFavorite() = press(KeyEvent.KEYCODE_1)

    fun requestViewerDelete() {
        press(KeyEvent.KEYCODE_3)
        awaitDeleteConsent()
    }

    fun openDetailsFromGrid() = press(KeyEvent.KEYCODE_5)

    fun openDetailsFromViewerWithClick() {
        clickText("Details", substring = true)
    }

    fun startSelectedAlbumSlideshowWithClick() {
        awaitText("2 Slideshow")
        clickText("2 Slideshow")
        waitForIdle()
    }

    fun openSettings() {
        press(KeyEvent.KEYCODE_8)
        awaitText("Settings")
    }

    fun openSortAndFilter() {
        press(KeyEvent.KEYCODE_7)
        awaitText("Sort & filter")
    }

    fun dismiss() = back()

    fun close() = back()

    fun awaitResult(results: List<DeleteResult>, predicate: (DeleteResult) -> Boolean) {
        awaitCondition { results.any(predicate) }
    }
}

class SelectionRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun enterFromSingleItemActions() = press(KeyEvent.KEYCODE_6)

    fun awaitSelected(count: Int) = awaitContains("$count selected")

    fun awaitMessage(text: String) = awaitText(text)

    fun moveRight() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun moveLeft() = press(KeyEvent.KEYCODE_DPAD_LEFT)

    fun toggleFocusedItem() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun openMoreActions() = press(KeyEvent.KEYCODE_STAR)

    fun selectAll() = press(KeyEvent.KEYCODE_1)

    fun clearSelection() = press(KeyEvent.KEYCODE_2)

    fun finish() = press(KeyEvent.KEYCODE_3)

    /** Call opens the dialog; the real Delete row is clicked and settled. */
    fun requestDeleteWithPointer() {
        press(KeyEvent.KEYCODE_CALL)
        awaitAtLeastOneText("2 Delete")
        clickText("2 Delete")
        waitForIdle()
        awaitDeleteConsent()
    }

    fun requestDeleteWithKeyboard() {
        press(KeyEvent.KEYCODE_CALL)
        awaitText("2 Delete")
        press(KeyEvent.KEYCODE_2)
        awaitDeleteConsent()
    }

    fun close() = back()
}

class DetailsRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitOpen() = awaitText("Dimensions")

    fun awaitTitle() = awaitText("Details")

    fun awaitMetadata(value: String) = awaitText(value)

    fun scrollDown() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun scrollUp() = press(KeyEvent.KEYCODE_DPAD_UP)

    fun close() = back()
}
