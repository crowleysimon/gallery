package com.crowleysimon.gallery.ui.screens.photos

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelectionScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val items: List<MediaItem> = (0 until 6).map { galleryItem(it) }
    private var state by mutableStateOf(selectionState(selected = listOf(0, 2)))

    private var toggled = mutableListOf<String>()
    private var selectAllCalls = 0
    private var clearCalls = 0
    private var doneCalls = 0
    private var searchCalls = 0
    private val shared = mutableListOf<List<String>>()
    private val deleted = mutableListOf<List<String>>()

    private fun selectionState(selected: List<Int>): PhotosUiState = PhotosUiState(
        groups = listOf(GalleryGroup(title = null, items = items)),
        total = items.size,
        loading = false,
        focusUri = items[0].uri,
        columns = 3,
        selectionMode = true,
        selectedUris = selected.map { items[it].uri },
    )

    private fun setScreen(controller: AppController? = null) {
        composeRule.setContent {
            GalleryTheme {
                PhotosScreen(
                    state = state,
                    callbacks = PhotosCallbacks(
                        onFocus = { uri -> state = state.copy(focusUri = uri) },
                        onActivate = {},
                        onCall = {},
                        onTabSelected = {},
                        onSelectMore = {},
                        onExit = {},
                        onActions = {},
                        onToggleSelection = { uri ->
                            toggled += uri
                            state = state.copy(
                                selectedUris = if (uri in state.selectedUris) {
                                    state.selectedUris - uri
                                } else {
                                    state.selectedUris + uri
                                },
                            )
                        },
                        onSelectAll = {
                            selectAllCalls++
                            state = state.copy(selectedUris = items.map { it.uri })
                        },
                        onClearSelection = {
                            clearCalls++
                            state = state.copy(selectedUris = emptyList())
                        },
                        onDoneSelection = {
                            doneCalls++
                            state = state.copy(selectionMode = false, selectedUris = emptyList())
                        },
                        onShare = { shared += it },
                        onDelete = { deleted += it },
                        onSearch = { searchCalls++ },
                    ),
                    controller = controller,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun theHeaderAndTilesShowTheSelection() {
        setScreen()

        composeRule.onNodeWithText("2 selected", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag("tile-selected", useUnmergedTree = true)
            .assertCountEquals(2)
        composeRule.onNodeWithContentDescription(items[1].name).assertExists()
    }

    @Test
    fun selectionHintsReplaceTheNormalGridHints() {
        setScreen()

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-▲").assertDoesNotExist()
    }

    @Test
    fun okTogglesTheFocusedItemAndUpStaysInTheGrid() {
        setScreen()
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(listOf(items[0].uri), toggled) }

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()
        composeRule.onNodeWithTag("tab-strip").assertIsDisplayed()
    }

    @Test
    fun callOpensTheSelectionActionsAndShareAndDeleteRunWithEverySelectedUri() {
        setScreen()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.onNodeWithTag("selection-dialog").assertIsFocused()
        composeRule.onNodeWithText("1 Share").assertIsDisplayed()
        composeRule.onNodeWithText("2 Delete").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.onNodeWithTag("selection-dialog").performKeyInput { pressKey(Key.One) }
        composeRule.waitForIdle()

        assertEquals(listOf(state.selectedUris), shared)
        composeRule.onNodeWithTag("selection-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.onNodeWithTag("selection-dialog").performKeyInput { pressKey(Key.Two) }
        composeRule.waitForIdle()

        assertEquals(listOf(state.selectedUris), deleted)
        composeRule.onNodeWithTag("selection-dialog").assertDoesNotExist()
    }

    @Test
    fun starOpensSelectAllClearAndDone() {
        setScreen()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithText("1 Select all").assertIsDisplayed()
        composeRule.onNodeWithText("2 Clear selection").assertIsDisplayed()
        composeRule.onNodeWithText("3 Done").assertIsDisplayed()

        composeRule.onNodeWithTag("selection-dialog").performKeyInput { pressKey(Key.One) }
        composeRule.runOnIdle {
            assertEquals(1, selectAllCalls)
            assertEquals(items.size, state.selectedUris.size)
        }

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithTag("selection-dialog").performKeyInput { pressKey(Key.Two) }
        composeRule.runOnIdle {
            assertEquals(1, clearCalls)
            assertTrue(state.selectedUris.isEmpty())
        }

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithTag("selection-dialog").performKeyInput { pressKey(Key.Three) }
        composeRule.runOnIdle { assertEquals(1, doneCalls) }
    }

    @Test
    fun backLeavesSelectionWithoutLeavingTheScreen() {
        setScreen()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertEquals(1, doneCalls)
        composeRule.onNodeWithTag("photo-grid").assertIsDisplayed()
    }

    @Test
    fun dialogBackDismissesOnlyTheDialog() {
        setScreen()
        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Call) }

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selection-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("photo-grid").assertIsDisplayed()
        assertEquals(0, doneCalls)
        assertTrue(state.selectionMode)
    }

    @Test
    fun hardwareCallAndStarOpenTheirMenusAndPoundSearches() {
        val controller = AppController(Navigator())
        setScreen(controller)

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        composeRule.onNodeWithText("1 Share").assertIsDisplayed()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Star))
        }
        composeRule.onNodeWithText("1 Select all").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selection-dialog").assertDoesNotExist()
    }

    @Test
    fun selectionMenuUsesInScreenOverlayAndCancelDismissesIt() {
        setScreen()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.onNodeWithTag("numbered-menu-cancel").assertIsDisplayed()
        composeRule.onAllNodes(isDialog()).assertCountEquals(0)

        composeRule.onNodeWithTag("numbered-menu-cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("selection-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()
        assertEquals(0, doneCalls)
        assertTrue(state.selectionMode)
    }
}
