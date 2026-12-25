package com.crowleysimon.gallery.testing.robots.activity

import android.view.KeyEvent
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.GalleryComposeRule

class ViewerRobot(
    composeRule: GalleryComposeRule,
    flow: FlowTestBase,
) : ActivityScreenRobot(composeRule, flow) {
    fun awaitItem(filename: String) = awaitText(filename)

    fun awaitItemGone(filename: String) = awaitNoText(filename)

    fun awaitHint(text: String) = awaitText(text)

    fun awaitHintGone(text: String) = awaitNoText(text)

    fun awaitStopHint(text: String) = awaitAtLeastOneText(text)

    fun awaitMessage(text: String) = awaitText(text)

    fun openActions() = press(KeyEvent.KEYCODE_STAR)

    fun openSearch() = press(KeyEvent.KEYCODE_POUND)

    fun pageRight() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun pageDown() = press(KeyEvent.KEYCODE_DPAD_DOWN)

    fun pageLeft() = press(KeyEvent.KEYCODE_DPAD_LEFT)

    fun zoomIn() = press(KeyEvent.KEYCODE_DPAD_UP)

    fun panRight() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun resetToFit() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun startSlideshow() = press(KeyEvent.KEYCODE_CALL)

    fun stopSlideshowWithOk() = press(KeyEvent.KEYCODE_DPAD_CENTER)

    fun stopSlideshowWithBack() = back()

    fun burstToggleChrome(repeats: Int) = burst(KeyEvent.KEYCODE_DPAD_CENTER, repeats)

    fun burstStartSlideshow(repeats: Int) = burst(KeyEvent.KEYCODE_CALL, repeats)

    fun burstTogglePlayback(repeats: Int) = burst(KeyEvent.KEYCODE_DPAD_CENTER, repeats)

    fun resumeVideoWithCall() = press(KeyEvent.KEYCODE_CALL)

    fun seekForward() = press(KeyEvent.KEYCODE_DPAD_RIGHT)

    fun seekBackward() = press(KeyEvent.KEYCODE_DPAD_LEFT)

    fun assertImagePresent() = assertTagExists("viewer-image")

    fun close() = back()
}
