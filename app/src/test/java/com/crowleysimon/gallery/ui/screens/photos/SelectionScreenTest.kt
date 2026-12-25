package com.crowleysimon.gallery.ui.screens.photos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.photos.SelectionScreenRobot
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
    val composeRule = ComponentActivityHarness()
    private val screen = SelectionScreenRobot(composeRule)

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
        screen.setContent {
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
        screen.waitForIdle()
    }

    @Test
    fun theHeaderAndTilesShowTheSelection() {
        setScreen()

        screen.assertSelectionCountDisplayed(2)
        screen.assertSelectedTileCount(2)
        screen.assertPhotoExists(items[1].name)
    }

    @Test
    fun selectionHintsReplaceTheNormalGridHints() {
        setScreen()

        screen.assertHintExists("Call")
        screen.assertHintExists("*")
        screen.assertHintExists("#")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")
        screen.assertHintAbsent("▲")
    }

    @Test
    fun okTogglesTheFocusedItemAndUpStaysInTheGrid() {
        setScreen()
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionCenter)
        screen.runOnIdle { assertEquals(listOf(items[0].uri), toggled) }

        screen.pressGridKey(Key.DirectionUp)
        screen.assertGridFocused()
        screen.assertTabsDisplayed()
    }

    @Test
    fun callOpensTheSelectionActionsAndShareAndDeleteRunWithEverySelectedUri() {
        setScreen()

        screen.pressGridKey(Key.Call)
        screen.assertSelectionDialogFocused()
        screen.assertTextDisplayed("1 Share")
        screen.assertTextDisplayed("2 Delete")
        screen.assertHintBarAbsent()

        screen.pressSelectionDialogKey(Key.One)
        screen.waitForIdle()

        assertEquals(listOf(state.selectedUris), shared)
        screen.assertSelectionDialogAbsent()
        screen.assertGridFocused()

        screen.pressGridKey(Key.Call)
        screen.pressSelectionDialogKey(Key.Two)
        screen.waitForIdle()

        assertEquals(listOf(state.selectedUris), deleted)
        screen.assertSelectionDialogAbsent()
    }

    @Test
    fun starOpensSelectAllClearAndDone() {
        setScreen()

        screen.pressGridKey(Key.Multiply)
        screen.assertTextDisplayed("1 Select all")
        screen.assertTextDisplayed("2 Clear selection")
        screen.assertTextDisplayed("3 Done")

        screen.pressSelectionDialogKey(Key.One)
        screen.runOnIdle {
            assertEquals(1, selectAllCalls)
            assertEquals(items.size, state.selectedUris.size)
        }

        screen.pressGridKey(Key.Multiply)
        screen.pressSelectionDialogKey(Key.Two)
        screen.runOnIdle {
            assertEquals(1, clearCalls)
            assertTrue(state.selectedUris.isEmpty())
        }

        screen.pressGridKey(Key.Multiply)
        screen.pressSelectionDialogKey(Key.Three)
        screen.runOnIdle { assertEquals(1, doneCalls) }
    }

    @Test
    fun backLeavesSelectionWithoutLeavingTheScreen() {
        setScreen()

        screen.pressScreenBack()

        assertEquals(1, doneCalls)
        screen.assertGridDisplayed()
    }

    @Test
    fun dialogBackDismissesOnlyTheDialog() {
        setScreen()
        screen.pressGridKey(Key.Call)

        screen.pressScreenBack()

        screen.assertSelectionDialogAbsent()
        screen.assertGridDisplayed()
        assertEquals(0, doneCalls)
        assertTrue(state.selectionMode)
    }

    @Test
    fun hardwareCallAndStarOpenTheirMenusAndPoundSearches() {
        val controller = AppController(Navigator())
        setScreen(controller)

        screen.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        screen.assertTextDisplayed("1 Share")
        screen.pressScreenBack()

        screen.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Star))
        }
        screen.assertTextDisplayed("1 Select all")

        screen.pressScreenBack()
        screen.assertSelectionDialogAbsent()
    }

    @Test
    fun selectionMenuUsesInScreenOverlayAndCancelDismissesIt() {
        setScreen()

        screen.pressGridKey(Key.Call)
        screen.assertCancelDisplayed()
        screen.assertNativeDialogCount(0)

        screen.clickCancel()
        screen.waitForIdle()

        screen.assertSelectionDialogAbsent()
        screen.assertGridFocused()
        assertEquals(0, doneCalls)
        assertTrue(state.selectionMode)
    }
}
