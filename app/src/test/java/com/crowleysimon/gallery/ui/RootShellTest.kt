package com.crowleysimon.gallery.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.SaveableStateHolder
import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import com.crowleysimon.gallery.testing.robots.shell.RootShellRobot
import com.crowleysimon.gallery.testing.robots.shell.SaveableRootStateRobot
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Root tab slot routing and saveable root state eviction. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RootShellTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val shell = RootShellRobot(harness)
    private val savedState = SaveableRootStateRobot(harness)

    @Test
    fun eachRootTabComposesItsOwnSlot() {
        shell.showRoot(RootTab.ALBUMS)
        shell.assertContentDisplayed("albums-content")
        shell.assertContentAbsent("photos-content")
        shell.assertContentAbsent("favorites-content")
    }

    @Test
    fun switchingTabsReplacesTheRootAndComposesTheNewSlot() {
        val navigator = shell.showRoot(RootTab.ALBUMS)
        shell.selectTab(RootTab.FAVORITES)
        shell.assertContentDisplayed("favorites-content")
        shell.assertContentAbsent("albums-content")

        shell.selectTab(RootTab.PHOTOS)
        shell.assertContentDisplayed("photos-content")
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun poppedNonRootStateIsEvictedWhileRootTabStateIsKept() {
        val holder = RecordingStateHolder()
        val details = Screen.Details("content://media/external/images/media/1")
        val album = Screen.Album("camera")

        evictScreenState(holder, details)
        evictScreenState(holder, album)
        evictScreenState(holder, Screen.Root(RootTab.PHOTOS))

        assertEquals(listOf(details.saveKey(), album.saveKey()), holder.removed)
    }

    @Test
    fun galleryRootInstallsTheNavigatorEvictionHook() {
        val navigator = shell.showRoot(RootTab.PHOTOS)
        assertTrue(navigator.onScreenRemoved != null)
    }

    @Test
    fun aRealSaveableHolderForgetsPoppedScreensButKeepsRootTabState() {
        savedState.render()
        savedState.click("root-state")
        savedState.click("details-state")
        savedState.click("details-state")
        savedState.assertValue("root-state", 1)
        savedState.assertValue("details-state", 2)

        savedState.hideBoth()
        evictScreenState(savedState.holder, Screen.Details("content://media/external/images/media/1"))

        savedState.restoreBoth()
        // Replaced root tabs retain state; a popped Details route starts clean.
        savedState.assertValue("root-state", 1)
        savedState.assertValue("details-state", 0)
    }

    private class RecordingStateHolder : SaveableStateHolder {
        val removed = mutableListOf<Any>()

        @Composable
        override fun SaveableStateProvider(key: Any, content: @Composable () -> Unit) {
            content()
        }

        override fun removeState(key: Any) {
            removed += key
        }
    }
}
