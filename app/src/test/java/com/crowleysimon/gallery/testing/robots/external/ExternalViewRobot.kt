package com.crowleysimon.gallery.testing.robots.external

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.MainActivity
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

/** Owns external ACTION_VIEW intents and the host lifecycle used by those flows. */
class ExternalViewRobot : TestRule {
    private val composeRule: ComposeTestRule = createEmptyComposeRule()

    override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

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
            block(ExternalViewerRobot(composeRule, scenario = scenario))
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
            block(ExternalViewerRobot(composeRule, controller = controller))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

/** Viewer-specific queries and the actual external host's lifecycle. */
class ExternalViewerRobot(
    private val composeRule: ComposeTestRule,
    private val scenario: ActivityScenario<MainActivity>? = null,
    private val controller: ActivityController<MainActivity>? = null,
) {
    fun awaitViewerRoot() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("viewer-root").fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun awaitFileName(name: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun assertViewerDisplayed(name: String) {
        composeRule.onNodeWithTag("viewer-root").assertIsDisplayed()
        composeRule.onNodeWithText(name).assertIsDisplayed()
    }

    fun assertNoViewer() {
        composeRule.onNodeWithTag("viewer-root").assertDoesNotExist()
    }

    fun awaitPermissionScreen() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("permission-screen").fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun backFinishesExternalView() {
        requireNotNull(scenario).onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(activity.isFinishing)
        }
    }

    /** This is a fresh ACTION_VIEW intent without a component, matching the original. */
    fun receiveNewIntent(uri: Uri, mimeType: String) {
        val next = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
        composeRule.runOnUiThread { requireNotNull(controller).newIntent(next) }
    }
}
