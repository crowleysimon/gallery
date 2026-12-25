package com.crowleysimon.gallery.testing.robots.external

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.MainActivity
import com.crowleysimon.gallery.testing.robots.ComposeRobot
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

/** Owns external ACTION_VIEW intents and the host lifecycle used by those flows. */
class ExternalViewRobot : ComposeRobot<androidx.compose.ui.test.junit4.ComposeTestRule>(
    androidx.compose.ui.test.junit4.v2.createEmptyComposeRule(),
) {
    fun launchView(uri: Uri, mimeType: String, block: (ExternalViewerRobot) -> Unit) {
        launchIntent(viewIntent(uri, mimeType), block)
    }

    fun launchMissingData(block: (ExternalViewerRobot) -> Unit) {
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            MainActivity::class.java,
        ).apply { action = Intent.ACTION_VIEW }
        launchIntent(intent, block)
    }

    private fun viewIntent(uri: Uri, mimeType: String) = Intent(
        ApplicationProvider.getApplicationContext(),
        MainActivity::class.java,
    ).apply {
        action = Intent.ACTION_VIEW
        setDataAndType(uri, mimeType)
    }

    private fun launchIntent(intent: Intent, block: (ExternalViewerRobot) -> Unit) {
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            block(ExternalViewerRobot(this, scenario))
        }
    }

    /** Keeps controller.newIntent and its pause/stop/destroy lifecycle explicit. */
    fun launchForNewIntent(
        initialUri: Uri,
        initialMimeType: String,
        block: (ExternalViewerRobot) -> Unit,
    ) {
        val controller = Robolectric.buildActivity(
            MainActivity::class.java,
            viewIntent(initialUri, initialMimeType),
        ).setup()
        try {
            block(ExternalViewerRobot(this, controller = controller))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

/** Viewer-specific queries and the actual external host's lifecycle. */
class ExternalViewerRobot(
    owner: ExternalViewRobot,
    private val scenario: ActivityScenario<MainActivity>? = null,
    private val controller: ActivityController<MainActivity>? = null,
) : ScreenRobot<ExternalViewRobot>(owner) {
    fun awaitViewerRoot() = waitUntil {
        driver.tagCount("viewer-root") > 0
    }

    fun awaitFileName(name: String) = waitUntil { textExists(name) }

    fun assertViewerDisplayed(name: String) {
        assertTagDisplayed("viewer-root")
        assertTextDisplayed(name)
    }

    fun assertNoViewer() = assertTagAbsent("viewer-root")

    fun awaitPermissionScreen() = waitUntil { driver.tagCount("permission-screen") > 0 }

    fun backFinishesExternalView() {
        requireNotNull(scenario).onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(activity.isFinishing)
        }
    }

    /** This is a fresh ACTION_VIEW intent without a component, matching the original. */
    fun receiveNewIntent(uri: Uri, mimeType: String) {
        val next = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
        runOnUiThread { requireNotNull(controller).newIntent(next) }
    }
}
