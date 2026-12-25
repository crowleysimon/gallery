package com.crowleysimon.gallery.testing.robots.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.LifecycleOwner
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.screens.viewer.ViewerCallbacks
import com.crowleysimon.gallery.ui.screens.viewer.ViewerUiState
import com.crowleysimon.gallery.ui.screens.viewer.ViewerViewModel

/** Video surface, transport, playback controls, and route lifecycle behavior. */
class VideoViewerRobot(
    harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ViewerRobot(harness) {
    fun showVideo(
        state: () -> ViewerUiState,
        callbacks: ViewerCallbacks,
        controller: AppController,
    ) = showVideoViewer(state, callbacks, controller) { modifier ->
        Box(modifier = modifier.testTag(VIDEO_SURFACE))
    }

    fun showVideoRoute(
        screen: Screen.Viewer,
        controller: AppController,
        owner: LifecycleOwner,
        viewModel: ViewerViewModel,
    ) = showRoute(screen, controller, owner, viewModel, captureHostView = false, removable = true)

    fun removeVideoRoute() = removeRoute()

    fun assertVideoSurfaceDisplayed() = screen.assertTagDisplayed(VIDEO_SURFACE)
    fun assertTransportDisplayed() = screen.assertTagDisplayed(VIDEO_TRANSPORT)
    fun assertTransportAbsent() = screen.assertTagAbsent(VIDEO_TRANSPORT)
    fun assertVideoErrorDisplayed() = screen.assertTagDisplayed(VIDEO_ERROR)
    fun assertPositionDurationDisplayed(text: String) = assertViewerTextDisplayed(text)
    fun assertPlaybackLabelPresent(label: String) = assertTextPresent(label)

    fun settlePlaybackState() = settle()

    private companion object {
        const val VIDEO_SURFACE = "video-surface"
        const val VIDEO_TRANSPORT = "video-transport"
        const val VIDEO_ERROR = "video-error"
    }
}
