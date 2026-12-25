package com.crowleysimon.gallery.testing.robots.viewer

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.screens.viewer.ViewerCallbacks
import com.crowleysimon.gallery.ui.screens.viewer.ViewerRoute
import com.crowleysimon.gallery.ui.screens.viewer.ViewerScreen
import com.crowleysimon.gallery.ui.screens.viewer.ViewerUiState
import com.crowleysimon.gallery.ui.screens.viewer.ViewerViewModel
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.time.Clock
import org.junit.rules.TestRule

/** Photo paging, zoom, chrome, and actions-menu behavior for the v2 viewer owner. */
open class ViewerRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : TestRule by harness {
    protected val screen = object : ScreenRobot<ComponentActivityHarness>(harness) {}
    private var viewerVisible by mutableStateOf(true)
    private var routeVisible by mutableStateOf(true)
    private var localView: View? = null

    /**
     * Keeps the test's state read inside composition: passing a fixed value here would
     * detach its MutableState producer and stop recomposition after playback or paging.
     */
    fun showViewer(
        state: () -> ViewerUiState,
        callbacks: ViewerCallbacks,
        controller: AppController,
        clock: Clock,
    ) {
        viewerVisible = true
        screen.setContent {
            CaptureHost()
            GalleryTheme {
                if (viewerVisible) {
                    ViewerScreen(
                        state = state(),
                        callbacks = callbacks,
                        controller = controller,
                        clock = clock,
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
        settle()
    }

    protected fun showVideoViewer(
        state: () -> ViewerUiState,
        callbacks: ViewerCallbacks,
        controller: AppController,
        videoSurface: @Composable (Modifier) -> Unit,
    ) {
        viewerVisible = true
        screen.setContent {
            CaptureHost()
            GalleryTheme {
                if (viewerVisible) {
                    ViewerScreen(
                        state = state(),
                        callbacks = callbacks,
                        controller = controller,
                        videoSurface = videoSurface,
                    )
                }
            }
        }
        settle()
    }

    /** Renders the original route and lifecycle owner; its state is never replaced by a fixture. */
    protected fun showRoute(
        screen: Screen.Viewer,
        controller: AppController,
        owner: LifecycleOwner,
        viewModel: ViewerViewModel,
        captureHostView: Boolean,
        removable: Boolean,
    ) {
        routeVisible = true
        this.screen.setContent {
            if (captureHostView) CaptureHost()
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                GalleryTheme {
                    if (!removable || routeVisible) {
                        ViewerRoute(
                            screen = screen,
                            controller = controller,
                            onClose = {},
                            onShare = {},
                            onDelete = {},
                            onDetails = {},
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }
    }

    fun showSlideshowRoute(
        screen: Screen.Viewer,
        controller: AppController,
        owner: LifecycleOwner,
        viewModel: ViewerViewModel,
        captureHostView: Boolean,
    ) = showRoute(screen, controller, owner, viewModel, captureHostView, removable = false)

    @Composable
    private fun CaptureHost() {
        localView = LocalView.current
    }

    /** Native Compose key input on the focused viewer, not a controller hardware-key dispatch. */
    fun pressViewerKey(key: Key) = screen.keyInput(listOf(key), tag = VIEWER_ROOT)

    /** Native Compose key input while the actions dialog owns focus. */
    fun pressActionsKey(key: Key) = screen.keyInput(listOf(key), tag = ACTIONS_DIALOG)

    /** Explicitly separate the AppController hardware-key path from Compose key input. */
    fun handleHardwareKey(controller: AppController, key: HardwareKey): Boolean = controller.handleKey(key)

    fun <T> updateOnIdle(action: () -> T): T = screen.runOnIdle(action)

    fun settle() = screen.waitForIdle()

    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) =
        screen.waitUntil(timeoutMillis, condition)

    fun pressBack() {
        screen.runOnUiThread {
            harness.activity.onBackPressedDispatcher.onBackPressed()
        }
        settle()
    }

    fun removeViewer() {
        updateOnIdle { viewerVisible = false }
        settle()
    }

    protected fun removeRoute() {
        updateOnIdle { routeVisible = false }
        settle()
    }

    fun isKeepingScreenOn(): Boolean = updateOnIdle { requireNotNull(localView).keepScreenOn }

    fun assertViewerFocused() = screen.assertTagFocused(VIEWER_ROOT)
    fun assertViewerDisplayed() = screen.assertTagDisplayed(VIEWER_ROOT)
    fun assertActionsFocused() = screen.assertTagFocused(ACTIONS_DIALOG)
    fun assertActionsDisplayed() = screen.assertTagDisplayed(ACTIONS_DIALOG)
    fun assertActionsAbsent() = screen.assertTagAbsent(ACTIONS_DIALOG)
    fun assertHintBarAbsent() = screen.assertTagAbsent(HINT_BAR)
    fun assertActionsShareViewerCompositionRoot() =
        screen.assertSameSemanticsRoot(VIEWER_ROOT, ACTIONS_DIALOG)
    fun assertPhotoPresent() = screen.assertTagExists(VIEWER_IMAGE)
    fun assertPhotoAbsent() = screen.assertTagAbsent(VIEWER_IMAGE)
    fun assertChromeDisplayed() = screen.assertTagDisplayed(VIEWER_CHROME)
    fun assertChromeAbsent() = screen.assertTagAbsent(VIEWER_CHROME)

    fun assertHintPresent(hint: String) = screen.assertTagExists("hint-$hint")
    fun assertHintAbsent(hint: String) = screen.assertTagAbsent("hint-$hint")
    fun clickHint(hint: String) = screen.clickTag("hint-$hint")

    fun assertTextPresent(text: String) = screen.assertTextExists(text)
    fun assertViewerTextDisplayed(text: String) = screen.assertTextDisplayed(text)
    fun assertViewerTextAbsent(text: String) = screen.assertTextAbsent(text)

    protected companion object {
        const val VIEWER_ROOT = "viewer-root"
        const val ACTIONS_DIALOG = "viewer-actions-dialog"
        const val HINT_BAR = "hint-bar"
        const val VIEWER_IMAGE = "viewer-image"
        const val VIEWER_CHROME = "viewer-chrome"
    }
}
