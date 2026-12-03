package com.crowleysimon.gallery.ui.components

import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.isNotFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.requestFocus
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HintBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hintsRenderAndTapsRunTheirAction() {
        var tapped = 0
        composeRule.setContent {
            GalleryTheme {
                HintBar(
                    hints = listOf(
                        Hint("OK", "Open", onClick = { tapped++ }),
                        Hint("#", "Search", onClick = { tapped += 10 }),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText("Search").assertIsDisplayed()
        composeRule.onNodeWithText("Open").performClick()
        composeRule.onNodeWithText("Search").performClick()
        assertEquals(11, tapped)
    }

    @Test
    fun hintBarAndCellsCannotTakeFocusWhileCellsStayTappable() {
        var tapped = 0
        composeRule.setContent {
            GalleryTheme {
                HintBar(
                    hints = listOf(
                        Hint("OK", "Open", onClick = { tapped++ }),
                        Hint("#", "Search", onClick = { tapped += 10 }),
                    ),
                )
            }
        }

        // A Column without clickable/focusable semantics is never a focus target.
        composeRule.onNodeWithTag("hint-bar").assert(isNotFocusable())
        listOf("hint-OK", "hint-#").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertHasClickAction()
                // clickable always defines Focused=false, so isNotFocusable() cannot
                // express this; a focus request must leave the cell unfocused instead.
                .requestFocus()
                .assertIsNotFocused()
        }
        composeRule.onNodeWithTag("hint-OK").performClick()
        assertEquals(1, tapped)
    }

    @Test
    fun theProvidedStyleDrivesEveryBarAndLoadsAfterTheFirstValue() {
        var style by mutableStateOf<HintBarStyle?>(null)
        composeRule.setContent {
            GalleryTheme {
                ProvideHintBarStyle(style) {
                    HintBar(hints = listOf(Hint("OK", "Open", onClick = {})))
                }
            }
        }

        // Before the store's first value the root reserves the space but does
        // not flash a Full or Off bar.
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.runOnIdle { style = HintBarStyle.FULL }
        composeRule.onNodeWithTag("hint-bar").assertExists()

        composeRule.runOnIdle { style = HintBarStyle.OFF }
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.runOnIdle { style = HintBarStyle.COMPACT }
        composeRule.onNodeWithTag("hint-bar").assertExists()
    }
}
