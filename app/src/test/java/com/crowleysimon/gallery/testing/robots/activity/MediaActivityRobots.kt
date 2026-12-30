package com.crowleysimon.gallery.testing.robots.activity

import android.view.KeyEvent
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowTestBase

class MediaActionsRobot(
    flow: FlowTestBase,
) : ActivityScreenRobot(flow) {
    fun awaitOpen() = awaitText("Actions")

    fun awaitOption(label: String) = awaitText(label)

    fun awaitOptionGone(label: String) = awaitNoText(label)

    fun favoriteFocusedItem() = press(KeyEvent.KEYCODE_2)

    fun unfavoriteFocusedItem() = press(KeyEvent.KEYCODE_2)

    fun rotateViewer() = press(KeyEvent.KEYCODE_6)

    fun toggleViewerFavorite() = press(KeyEvent.KEYCODE_1)

    fun requestViewerDelete() {
        press(KeyEvent.KEYCODE_3)
        awaitDeleteConsent()
    }

    fun openDetailsFromGrid() = press(KeyEvent.KEYCODE_5)

    fun openDetailsFromViewerWithClick() {
        composeRule.onNodeWithText("Details", substring = true).performClick()
    }

    fun startSelectedAlbumSlideshowWithClick() {
        awaitText("2 Slideshow")
        composeRule.onNodeWithText("2 Slideshow").performClick()
        composeRule.waitForIdle()
    }

    fun openSettings(keyCode: Int = KeyEvent.KEYCODE_8) {
        press(keyCode)
        awaitText("Settings")
    }

    fun openSortAndFilter(keyCode: Int = KeyEvent.KEYCODE_7) {
        press(keyCode)
        awaitText("Sort & filter")
    }

    fun dismiss() = back()

    fun close() = back()

    fun awaitResult(results: List<DeleteResult>, predicate: (DeleteResult) -> Boolean) {
        awaitCondition { results.any(predicate) }
    }
}

class SelectionRobot(
    flow: FlowTestBase,
) : ActivityScreenRobot(flow) {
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
        composeRule.onNodeWithText("2 Delete").performClick()
        composeRule.waitForIdle()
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
    flow: FlowTestBase,
) : ActivityScreenRobot(flow) {
    fun awaitOpen() = awaitText("Dimensions")

    fun awaitTitle() = awaitText("Details")

    fun awaitMetadata(value: String) = awaitText(value)

    fun scrollDown() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun scrollUp() = press(KeyEvent.KEYCODE_DPAD_UP)

    fun close() = back()
}

class SortFilterRobot(
    flow: FlowTestBase,
) : ActivityScreenRobot(flow) {
    fun awaitOption(label: String) = awaitText(label)

    fun moveToFilterRow() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun cycleNext() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun close() = back()
}

class SettingsRobot(
    flow: FlowTestBase,
) : ActivityScreenRobot(flow) {
    fun awaitLabel(label: String) = awaitText(label)

    fun awaitValue(value: String) = awaitText(value)

    fun moveDown() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun cycleNext() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun awaitPersisted(condition: () -> Boolean) = awaitCondition(condition)

    fun close() = back()
}
