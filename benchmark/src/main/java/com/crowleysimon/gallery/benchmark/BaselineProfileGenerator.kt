package com.crowleysimon.gallery.benchmark

import android.view.KeyEvent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupProfile() {
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = true,
        ) {
            grantMediaAccess()
            startActivityAndWait()
            device.waitForIdle()
        }
    }

    @Test
    fun baselineProfile() {
        rule.collect(packageName = PACKAGE_NAME) {
            grantMediaAccess()
            startActivityAndWait()
            device.waitForIdle()

            // Grid movement, wrap and scroll paths.
            repeat(6) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_DOWN) }
            repeat(6) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP) }
            repeat(3) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT) }
            repeat(3) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_LEFT) }

            // Viewer: open, navigate, zoom/pan, slideshow, back.
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
            device.waitForIdle()
            repeat(3) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT) }
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP)
            device.waitForIdle()
            repeat(2) { device.pressKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT) }
            device.pressKeyCode(KeyEvent.KEYCODE_CALL)
            device.waitForIdle()
            device.pressKeyCode(KeyEvent.KEYCODE_CALL)
            device.pressKeyCode(KeyEvent.KEYCODE_BACK)
            device.waitForIdle()

            // Actions menu and Details.
            device.pressKeyCode(KeyEvent.KEYCODE_STAR)
            device.waitForIdle()
            device.pressKeyCode(KeyEvent.KEYCODE_BACK)
            device.waitForIdle()

            // Tabs and album/favorites roots.
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP)
            device.waitForIdle()
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
            device.waitForIdle()
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
            device.waitForIdle()
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_UP)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_LEFT)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_LEFT)
            device.pressKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
            device.waitForIdle()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.grantMediaAccess() {
        device.executeShellCommand(
            "pm grant $PACKAGE_NAME android.permission.READ_MEDIA_IMAGES",
        )
        device.executeShellCommand(
            "pm grant $PACKAGE_NAME android.permission.READ_MEDIA_VIDEO",
        )
    }

    private companion object {
        const val PACKAGE_NAME = "com.crowleysimon.gallery"
    }
}
