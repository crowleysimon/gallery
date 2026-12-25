package com.crowleysimon.gallery.testing.robots

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpRect
import androidx.core.view.WindowInsetsCompat

/** Shared Compose operations, not Gallery-wide screen behavior. */
interface ScreenInteractions {
    fun setContent(insets: WindowInsetsCompat? = null, content: @Composable () -> Unit)
    fun waitForIdle()
    fun waitUntil(timeoutMillis: Long, condition: () -> Boolean)
    fun <T> runOnIdle(action: () -> T): T
    fun <T> runOnUiThread(action: () -> T): T
    fun textExists(text: String, substring: Boolean): Boolean
    fun assertTextExists(text: String, substring: Boolean)
    fun assertTextDisplayed(text: String, substring: Boolean)
    fun assertTextNotDisplayed(text: String, substring: Boolean)
    fun assertTextAbsent(text: String, substring: Boolean)
    fun textCount(text: String, substring: Boolean): Int
    fun assertDescriptionDisplayed(description: String)
    fun assertDescriptionExists(description: String)
    fun assertFirstTextDisplayed(text: String, substring: Boolean)
    fun dialogCount(): Int
    fun pressBack()
    fun assertSameSemanticsRoot(firstTag: String, secondTag: String)
    fun assertDescriptionAbsent(description: String)
    fun assertTagExists(tag: String)
    fun assertTagAbsent(tag: String)
    fun assertTagDisplayed(tag: String)
    fun assertTagNotDisplayed(tag: String)
    fun assertTagFocused(tag: String)
    fun assertTagNotFocused(tag: String)
    fun assertTagNotFocusable(tag: String)
    fun assertTextFieldNotFocused()
    fun assertTagText(tag: String, text: String)
    fun assertTagClickable(tag: String)
    fun textCount(text: String, substring: Boolean, useUnmergedTree: Boolean): Int
    fun tagCount(tag: String): Int
    fun tagCount(tag: String, useUnmergedTree: Boolean): Int
    fun clickText(text: String, substring: Boolean)
    fun clickFirstText(text: String, substring: Boolean)
    fun clickTag(tag: String)
    fun clickFirstTag(tag: String)
    fun clickDescription(description: String)
    fun focusTag(tag: String)
    fun keyInput(keys: List<Key>, tag: String?)
    fun typeText(text: String)
    fun submitText(tag: String)
    fun scrollToIndex(tag: String, index: Int)
    fun rootBounds(): DpRect
    fun tagBounds(tag: String): DpRect
    fun setClockAutoAdvance(enabled: Boolean)
    fun advanceTimeBy(milliseconds: Long)
    fun advanceFrame()
}
