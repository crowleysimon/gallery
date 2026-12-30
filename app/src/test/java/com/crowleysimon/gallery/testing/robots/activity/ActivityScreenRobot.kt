package com.crowleysimon.gallery.testing.robots.activity

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import com.crowleysimon.gallery.testing.FlowTestBase

/**
 * Common activity-screen mechanics backed directly by [FlowTestBase].
 * Hardware keys, back dispatch, and delete consent stay on the real activity
 * path; semantic checks use [FlowTestBase.composeRule]. Constructing a robot
 * never installs another rule or starts an activity.
 */
abstract class ActivityScreenRobot(
    protected val flow: FlowTestBase,
) {
    protected val composeRule get() = flow.composeRule

    protected fun press(keyCode: Int) = flow.key(keyCode)

    protected fun burst(keyCode: Int, repeats: Int) = flow.burst(keyCode, repeats)

    protected fun hold(keyCode: Int, repeats: Int) = flow.held(keyCode, repeats)

    protected fun back() = flow.pressBack()

    protected fun awaitText(text: String) = flow.awaitText(text)

    protected fun awaitNoText(text: String) = flow.awaitNoText(text)

    protected fun awaitContains(text: String) = flow.awaitContains(text)

    protected fun awaitItemCount(count: Int) = flow.awaitCount(count)

    /** Preserve waitUntilAtLeastOneExists rather than tightening to exactly one. */
    protected fun awaitAtLeastOneText(text: String) {
        composeRule.waitUntilAtLeastOneExists(hasText(text), timeoutMillis = 5_000)
    }

    /** Presence only: grid filenames are content descriptions, not visible text. */
    protected fun assertDescriptionPresent(description: String) {
        composeRule.onNodeWithContentDescription(description).assertExists()
    }

    protected fun awaitDeleteConsent() = flow.awaitDeleteConsentLaunched()

    /** Narrow predicate waits already present in the flow tests, with their timeout intact. */
    protected fun awaitCondition(condition: () -> Boolean) {
        composeRule.waitUntil(timeoutMillis = 5_000, condition = condition)
    }

    fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }
}
