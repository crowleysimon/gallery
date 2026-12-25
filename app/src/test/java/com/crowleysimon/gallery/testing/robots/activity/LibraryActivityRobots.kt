package com.crowleysimon.gallery.testing.robots.activity

import android.view.KeyEvent
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.GalleryComposeRule

class GalleryGridRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitItems(count: Int) = awaitItemCount(count)

    fun openFocusedItem() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun openFocusedWithCall() = press(KeyEvent.KEYCODE_CALL)

    fun openActions() = press(KeyEvent.KEYCODE_STAR)

    fun openSearch() = press(KeyEvent.KEYCODE_POUND)

    fun moveDown() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun moveRight() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun moveLeft() = press(KeyEvent.KEYCODE_DPAD_LEFT)

    fun repeatDown(repeats: Int) = hold(KeyEvent.KEYCODE_DPAD_DOWN, repeats)

    fun assertThumbnailPresent(filename: String) = assertDescriptionPresent(filename)
}

class FavoritesRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun openFromGrid(partialAccess: Boolean = false) {
        press(KeyEvent.KEYCODE_DPAD_UP)
        if (partialAccess) press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    fun awaitItems(count: Int) = awaitItemCount(count)

    fun awaitEmpty(message: String) = awaitText(message)

    fun openFirstItem() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun awaitStoredCount(expectedCount: Int, readCount: () -> Int) {
        awaitCondition { readCount() == expectedCount }
    }
}

class SearchRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitOpen() = awaitText("Query")

    /** Hardware letters reach the focused field through MainActivity.dispatchKeyEvent. */
    fun typeUsingHardwareKeyboard(text: String) {
        text.forEach { character ->
            val keyCode = when (character) {
                in 'a'..'z' -> KeyEvent.KEYCODE_A + (character - 'a')
                else -> error("only lower-case letters are used by this test: $character")
            }
            press(keyCode)
        }
    }

    fun awaitSingleResult(filename: String) = awaitText("1 $filename")

    fun awaitResultGone(resultRow: String) = awaitNoText(resultRow)

    fun openFirstResult() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun close() = back()
}

class AlbumsRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun openFromGrid() {
        press(KeyEvent.KEYCODE_DPAD_UP)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    fun awaitAlbumCount(count: Int) = awaitContains("$count albums")

    fun awaitAlbum(name: String) = awaitText(name)

    fun focusSecondAlbum() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_DOWN)
    }

    fun openFocusedAlbum() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun openFirstAlbum() {
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
    }

    fun awaitItems(count: Int) = awaitItemCount(count)

    fun openFirstItem() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun openActions() = press(KeyEvent.KEYCODE_STAR)

    fun openSearch() = press(KeyEvent.KEYCODE_POUND)

    fun close() = back()
}

class AccessRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitPartialBanner(text: String) = awaitText(text)

    fun focusPartialBanner(searchHint: String) {
        press(KeyEvent.KEYCODE_DPAD_UP)
        awaitNoText(searchHint)
    }

    fun assertPartialBannerFocused() = assertTagFocused("partial-banner")

    fun requestMoreAccess() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun awaitFullAccessRequest() {
        awaitCondition {
            flow.lastRequestedPermissions().toSet() == AccessChecker.permissions.toSet()
        }
    }

    fun awaitDeniedTitle(text: String) = awaitText(text)

    fun awaitDeniedTitleGone(text: String) = awaitNoText(text)
}
