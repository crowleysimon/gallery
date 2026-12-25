package com.crowleysimon.gallery.testing.robots

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isNotFocusable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.DpRect
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.crowleysimon.gallery.MainActivity
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Owns Compose mechanics; test classes use screen-specific vocabulary instead. */
open class ComposeRobot<R : ComposeTestRule>(
    protected val composeRule: R,
) : TestRule, ScreenInteractions {
    final override fun apply(base: Statement, description: Description): Statement =
        composeRule.apply(base, description)

    override fun setContent(insets: WindowInsetsCompat?, content: @Composable () -> Unit) {
        check(composeRule is ComposeContentTestRule) { "Content requires a content-capable rule" }
        composeRule.setContent {
            if (insets == null) {
                content()
            } else {
                RobotWindowInsetsOverride(insets, content)
            }
        }
    }
    override fun waitForIdle() = composeRule.waitForIdle()
    override fun waitUntil(timeoutMillis: Long, condition: () -> Boolean) =
        composeRule.waitUntil(timeoutMillis = timeoutMillis, condition = condition)
    override fun <T> runOnIdle(action: () -> T): T = composeRule.runOnIdle(action)
    override fun <T> runOnUiThread(action: () -> T): T = composeRule.runOnUiThread(action)
    override fun textExists(text: String, substring: Boolean): Boolean =
        composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    override fun assertTextExists(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertExists()
    }
    override fun assertTextDisplayed(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
    }
    override fun assertTextNotDisplayed(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertIsNotDisplayed()
    }
    override fun assertTextAbsent(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).assertDoesNotExist()
    }
    override fun textCount(text: String, substring: Boolean): Int = textCount(text, substring, false)
    override fun textCount(text: String, substring: Boolean, useUnmergedTree: Boolean): Int =
        composeRule.onAllNodesWithText(text, substring = substring, useUnmergedTree = useUnmergedTree)
            .fetchSemanticsNodes().size
    override fun assertDescriptionDisplayed(description: String) {
        composeRule.onNodeWithContentDescription(description).assertIsDisplayed()
    }
    override fun assertSameSemanticsRoot(firstTag: String, secondTag: String) {
        val firstRoot = composeRule.onNodeWithTag(firstTag).fetchSemanticsNode().root
        val secondRoot = composeRule.onNodeWithTag(secondTag).fetchSemanticsNode().root
        org.junit.Assert.assertSame(firstRoot, secondRoot)
    }
    override fun assertDescriptionAbsent(description: String) {
        composeRule.onNodeWithContentDescription(description).assertDoesNotExist()
    }
    override fun assertDescriptionExists(description: String) {
        composeRule.onNodeWithContentDescription(description).assertExists()
    }
    override fun assertFirstTextDisplayed(text: String, substring: Boolean) {
        composeRule.onAllNodesWithText(text, substring = substring).onFirst().assertIsDisplayed()
    }
    override fun dialogCount(): Int = composeRule.onAllNodes(isDialog()).fetchSemanticsNodes().size
    override fun assertTagExists(tag: String) {
        composeRule.onNodeWithTag(tag).assertExists()
    }
    override fun assertTagAbsent(tag: String) {
        composeRule.onNodeWithTag(tag).assertDoesNotExist()
    }
    override fun assertTagDisplayed(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }
    override fun assertTagNotDisplayed(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsNotDisplayed()
    }
    override fun assertTagFocused(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsFocused()
    }
    override fun assertTagNotFocused(tag: String) {
        composeRule.onNodeWithTag(tag).assertIsNotFocused()
    }
    override fun assertTagNotFocusable(tag: String) {
        composeRule.onNodeWithTag(tag).assert(isNotFocusable())
    }
    override fun assertTextFieldNotFocused() {
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
    }
    override fun assertTagText(tag: String, text: String) {
        composeRule.onNodeWithTag(tag).assertTextEquals(text)
    }
    override fun assertTagClickable(tag: String) {
        composeRule.onNodeWithTag(tag).assertHasClickAction()
    }
    override fun tagCount(tag: String): Int = tagCount(tag, useUnmergedTree = false)
    override fun tagCount(tag: String, useUnmergedTree: Boolean): Int =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = useUnmergedTree).fetchSemanticsNodes().size
    override fun clickText(text: String, substring: Boolean) {
        composeRule.onNodeWithText(text, substring = substring).performClick()
    }
    override fun clickFirstText(text: String, substring: Boolean) {
        composeRule.onAllNodesWithText(text, substring = substring).onFirst().performClick()
    }
    override fun clickTag(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
    }
    override fun clickFirstTag(tag: String) {
        composeRule.onAllNodesWithTag(tag).onFirst().performClick()
    }
    override fun clickDescription(description: String) {
        composeRule.onNodeWithContentDescription(description).performClick()
    }
    override fun focusTag(tag: String) {
        composeRule.onNodeWithTag(tag).requestFocus()
    }
    override fun keyInput(keys: List<Key>, tag: String?) {
        val node = if (tag == null) composeRule.onRoot() else composeRule.onNodeWithTag(tag)
        node.performKeyInput { keys.forEach { pressKey(it) } }
    }
    override fun typeText(text: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(text)
    }
    override fun submitText(tag: String) {
        composeRule.onNodeWithTag(tag).performImeAction()
    }
    override fun scrollToIndex(tag: String, index: Int) {
        composeRule.onNodeWithTag(tag).performScrollToIndex(index)
    }
    override fun rootBounds(): DpRect = composeRule.onAllNodes(isRoot())[0].getUnclippedBoundsInRoot()
    override fun tagBounds(tag: String): DpRect = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
    override fun setClockAutoAdvance(enabled: Boolean) {
        composeRule.mainClock.autoAdvance = enabled
    }
    override fun advanceTimeBy(milliseconds: Long) {
        composeRule.mainClock.advanceTimeBy(milliseconds)
    }
    override fun advanceFrame() = composeRule.mainClock.advanceTimeByFrame()

    @Suppress("UNCHECKED_CAST")
    override fun pressBack() {
        val owner = composeRule as? androidx.compose.ui.test.junit4.AndroidComposeTestRule<
            ActivityScenarioRule<ComponentActivity>, ComponentActivity
        > ?: error("Back requires an Android activity")
        runOnUiThread { owner.activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }
}

typealias GalleryComposeRule =
    androidx.compose.ui.test.junit4.AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Binds to MainActivity already owned by FlowTestBase without starting another one. */
class GalleryAppRobot(composeRule: GalleryComposeRule) : ComposeRobot<GalleryComposeRule>(composeRule) {
    val activity: MainActivity get() = composeRule.activity
    fun recreateActivity() = composeRule.activityRule.scenario.recreate()
    fun onActivity(action: (MainActivity) -> Unit) = composeRule.activityRule.scenario.onActivity(action)
}

/** v2 isolated content owner used by existing Gallery tests. */
class ScreenTestHarness : ComposeRobot<ComposeContentTestRule>(createComposeRule())

/** v2 ComponentActivity owner for screen tests that need lifecycle/focus behavior. */
class ComponentActivityHarness : ComposeRobot<
    androidx.compose.ui.test.junit4.AndroidComposeTestRule<
        ActivityScenarioRule<ComponentActivity>, ComponentActivity
    >
>(createAndroidComposeRule<ComponentActivity>()) {
    val activity: ComponentActivity get() = composeRule.activity
}

/** Explicit forwarding keeps default arguments usable on concrete screen facades. */
abstract class ScreenRobot<I : ScreenInteractions>(protected val driver: I) {
    fun setContent(insets: WindowInsetsCompat? = null, content: @Composable () -> Unit) =
        driver.setContent(insets, content)
    fun waitForIdle() = driver.waitForIdle()
    fun waitUntil(timeoutMillis: Long = 5_000, condition: () -> Boolean) =
        driver.waitUntil(timeoutMillis, condition)
    fun <T> runOnIdle(action: () -> T): T = driver.runOnIdle(action)
    fun <T> runOnUiThread(action: () -> T): T = driver.runOnUiThread(action)
    fun textExists(text: String, substring: Boolean = false) = driver.textExists(text, substring)
    fun assertTextExists(text: String, substring: Boolean = false) = driver.assertTextExists(text, substring)
    fun assertTextDisplayed(text: String, substring: Boolean = false) = driver.assertTextDisplayed(text, substring)
    fun assertTextNotDisplayed(text: String, substring: Boolean = false) = driver.assertTextNotDisplayed(text, substring)
    fun assertTextAbsent(text: String, substring: Boolean = false) = driver.assertTextAbsent(text, substring)
    fun textCount(text: String, substring: Boolean = false, useUnmergedTree: Boolean = false) =
        driver.textCount(text, substring, useUnmergedTree)
    fun assertDescriptionExists(description: String) = driver.assertDescriptionExists(description)
    fun assertFirstTextDisplayed(text: String, substring: Boolean = false) =
        driver.assertFirstTextDisplayed(text, substring)
    fun dialogCount(): Int = driver.dialogCount()
    fun assertSameSemanticsRoot(firstTag: String, secondTag: String) =
        driver.assertSameSemanticsRoot(firstTag, secondTag)
    fun assertDescriptionAbsent(description: String) = driver.assertDescriptionAbsent(description)
    fun assertTagExists(tag: String) = driver.assertTagExists(tag)
    fun assertTagAbsent(tag: String) = driver.assertTagAbsent(tag)
    fun assertTagDisplayed(tag: String) = driver.assertTagDisplayed(tag)
    fun assertTagNotDisplayed(tag: String) = driver.assertTagNotDisplayed(tag)
    fun assertTagFocused(tag: String) = driver.assertTagFocused(tag)
    fun assertTagNotFocused(tag: String) = driver.assertTagNotFocused(tag)
    fun assertTagNotFocusable(tag: String) = driver.assertTagNotFocusable(tag)
    fun assertTextFieldNotFocused() = driver.assertTextFieldNotFocused()
    fun assertTagText(tag: String, text: String) = driver.assertTagText(tag, text)
    fun assertTagClickable(tag: String) = driver.assertTagClickable(tag)
    fun tagCount(tag: String) = driver.tagCount(tag)
    fun tagCount(tag: String, useUnmergedTree: Boolean) = driver.tagCount(tag, useUnmergedTree)
    fun clickText(text: String, substring: Boolean = false) = driver.clickText(text, substring)
    fun clickFirstText(text: String, substring: Boolean = false) = driver.clickFirstText(text, substring)
    fun clickTag(tag: String) = driver.clickTag(tag)
    fun clickFirstTag(tag: String) = driver.clickFirstTag(tag)
    fun clickDescription(description: String) = driver.clickDescription(description)
    fun focusTag(tag: String) = driver.focusTag(tag)
    fun keyInput(keys: List<Key>, tag: String? = null) = driver.keyInput(keys, tag)
    fun typeText(text: String) = driver.typeText(text)
    fun submitText(tag: String) = driver.submitText(tag)
    fun scrollToIndex(tag: String, index: Int) = driver.scrollToIndex(tag, index)
    fun rootBounds() = driver.rootBounds()
    fun tagBounds(tag: String) = driver.tagBounds(tag)
    fun setClockAutoAdvance(enabled: Boolean) = driver.setClockAutoAdvance(enabled)
    fun advanceTimeBy(milliseconds: Long) = driver.advanceTimeBy(milliseconds)
    fun advanceFrame() = driver.advanceFrame()
}
