package com.crowleysimon.gallery.testing.robots.photos

import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import org.junit.Assert.assertEquals

/** Compose interactions specific to photo selection and its in-screen menu. */
class SelectionScreenRobot(
    driver: ComponentActivityHarness,
) : ScreenRobot<ComponentActivityHarness>(driver) {
    fun assertSelectionCountDisplayed(count: Int) = assertTextDisplayed("$count selected", substring = true)

    fun assertSelectedTileCount(expected: Int) {
        assertEquals(expected, tagCount(SELECTED_TILE, useUnmergedTree = true))
    }

    fun assertPhotoExists(name: String) = assertDescriptionExists(name)

    fun assertGridFocused() = assertTagFocused(PHOTO_GRID)

    fun assertGridDisplayed() = assertTagDisplayed(PHOTO_GRID)

    fun pressGridKey(key: Key) = keyInput(listOf(key), PHOTO_GRID)

    fun assertTabsDisplayed() = assertTagDisplayed(TAB_STRIP)

    fun assertSelectionDialogFocused() = assertTagFocused(SELECTION_DIALOG)

    fun assertSelectionDialogAbsent() = assertTagAbsent(SELECTION_DIALOG)

    fun pressSelectionDialogKey(key: Key) = keyInput(listOf(key), SELECTION_DIALOG)

    fun assertHintBarAbsent() = assertTagAbsent(HINT_BAR)

    fun assertHintExists(hint: String) = assertTagExists("hint-$hint")

    fun assertHintAbsent(hint: String) = assertTagAbsent("hint-$hint")

    fun assertNativeDialogCount(expected: Int) = assertEquals(expected, dialogCount())

    fun pressScreenBack() {
        driver.runOnUiThread { driver.activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun assertCancelDisplayed() = assertTagDisplayed(NUMBERED_MENU_CANCEL)

    fun clickCancel() = clickTag(NUMBERED_MENU_CANCEL)

    private companion object {
        const val PHOTO_GRID = "photo-grid"
        const val TAB_STRIP = "tab-strip"
        const val SELECTED_TILE = "tile-selected"
        const val SELECTION_DIALOG = "selection-dialog"
        const val HINT_BAR = "hint-bar"
        const val NUMBERED_MENU_CANCEL = "numbered-menu-cancel"
    }
}
