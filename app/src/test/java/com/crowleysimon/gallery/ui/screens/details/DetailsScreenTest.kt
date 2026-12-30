package com.crowleysimon.gallery.ui.screens.details

import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DetailsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var closeCalls = 0

    private fun setScreen(rows: List<DetailRow> = listOf(
        DetailRow(R.string.details_label_name, "Beach.jpg"),
        DetailRow(R.string.details_label_size, "2.4 MB"),
    )) {
        composeRule.setContent {
            GalleryTheme {
                DetailsScreen(
                    state = DetailsUiState(loading = false, title = "Beach.jpg", rows = rows),
                    onClose = { closeCalls++ },
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun rowsAreReadOnlyAndThereIsNoOkAction() {
        setScreen()

        composeRule.onNodeWithTag("details-screen").assertIsFocused()
        composeRule.onNodeWithText("Name").assertIsDisplayed()
        composeRule.onAllNodesWithText("Beach.jpg", substring = true).assertCountEquals(2)
        composeRule.onNodeWithText("2.4 MB").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
    }

    @Test
    fun downScrollsLongContentAndUpScrollsBack() {
        val rows = (0 until 30).map { DetailRow(R.string.details_label_name, "Value-$it") }
        setScreen(rows)
        composeRule.onNodeWithText("Value-29").assertIsNotDisplayed()

        repeat(25) {
            composeRule.onNodeWithTag("details-screen").performKeyInput {
                pressKey(Key.DirectionDown)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Value-29").assertIsDisplayed()

        repeat(25) {
            composeRule.onNodeWithTag("details-screen").performKeyInput {
                pressKey(Key.DirectionUp)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Value-0").assertIsDisplayed()
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertEquals(1, closeCalls)
    }
}
