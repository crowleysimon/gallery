package com.crowleysimon.gallery.testing.robots.delete

import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.screens.viewer.ViewerRoute
import com.crowleysimon.gallery.ui.screens.viewer.ViewerViewModel
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.rules.TestRule

/** Owns the v2 activity and Compose mechanics for isolated delete route flows. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteFlowRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    /** Renders the real route without disposing or replacing its real ViewModel/controller. */
    fun showViewerRoute(
        uri: String,
        viewModel: ViewerViewModel,
        onClose: () -> Unit,
    ) {
        setContent {
            GalleryTheme {
                ViewerRoute(
                    screen = Screen.Viewer(uri, ViewerSource.photos()),
                    controller = AppController(Navigator()),
                    onClose = onClose,
                    onShare = {},
                    onDelete = {},
                    onDetails = {},
                    viewModel = viewModel,
                )
            }
        }
    }

    /** Keeps the original test scheduler pumping inside the Compose wait guard. */
    fun awaitViewerLoaded(scheduler: TestCoroutineScheduler, viewModel: ViewerViewModel) {
        waitUntil(5_000L) {
            scheduler.advanceUntilIdle()
            viewModel.state.value.item != null
        }
    }

    /** Waits for the real route's close callback, with the original scheduler mechanics. */
    fun awaitViewerClosed(scheduler: TestCoroutineScheduler, closeCalls: () -> Int) {
        waitUntil(5_000L) {
            scheduler.advanceUntilIdle()
            closeCalls() > 0
        }
    }
}
