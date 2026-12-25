package com.crowleysimon.gallery.ui

import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import com.crowleysimon.gallery.testing.robots.hintbar.HintBarInsetRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The hint bar must retain the root bottom edge when navigation and IME insets change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HintBarEdgeToEdgeTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val inset = HintBarInsetRobot(harness)
    private val controller = AppController(Navigator())

    @Test
    fun searchHintBarStaysPinnedToTheRootWithTheImeInsetShowing() {
        inset.render(controller)
        harness.waitForIdle()
        inset.assertHintBarPinnedToRootBottom()
    }
}
