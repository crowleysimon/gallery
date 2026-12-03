package com.crowleysimon.gallery.ui.screens.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.gallery.BuildConfig
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    private fun newSettings(): SettingsStore {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(main.testDispatcher + Job()),
        ) { file }
        return SettingsStore(dataStore)
    }

    @Test
    fun adjustingCyclesEachChoiceAndPersistsIt() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val access = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = SettingsViewModel(settings, access)
        advanceUntilIdle()

        viewModel.adjustGridColumns(1)
        viewModel.adjustSlideshowSeconds(1)
        viewModel.adjustSort(1)
        viewModel.adjustFilter(1)
        viewModel.adjustHintBarStyle(1)
        advanceUntilIdle()

        assertEquals(2, viewModel.state.value.gridColumns)
        assertEquals(10, viewModel.state.value.slideshowSeconds)
        assertEquals(SortOrder.OLDEST, viewModel.state.value.sort)
        assertEquals(MediaFilter.IMAGES, viewModel.state.value.filter)
        assertEquals(HintBarStyle.COMPACT, viewModel.state.value.hintBarStyle)

        assertEquals(2, settings.gridColumns.first())
        assertEquals(10, settings.slideshowSeconds.first())
        assertEquals(SortOrder.OLDEST, settings.sort.first())
        assertEquals(MediaFilter.IMAGES, settings.filter.first())
        assertEquals(HintBarStyle.COMPACT, settings.hintBarStyle.first())
    }

    @Test
    fun rapidAdjustmentsKeepTheLatestValueEvenIfOlderWritesEmit() =
        runTest(main.testDispatcher) {
            val settings = newSettings()
            val access = AccessStateStore().apply { update(AccessState.Full) }
            val viewModel = SettingsViewModel(settings, access)
            advanceUntilIdle()

            // 3 -> 2 -> 3 -> 2. A stale 3 emission must not win.
            viewModel.adjustGridColumns(1)
            viewModel.adjustGridColumns(1)
            viewModel.adjustGridColumns(1)
            advanceUntilIdle()

            assertEquals(2, viewModel.state.value.gridColumns)
            assertEquals(2, settings.gridColumns.first())
        }

    @Test
    fun backwardAdjustmentsWrapAndFollowTheStore() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val access = AccessStateStore().apply { update(AccessState.Full) }
        settings.setGridColumns(2)
        settings.setSlideshowSeconds(3)
        settings.setSort(SortOrder.NEWEST)
        settings.setFilter(MediaFilter.ALL)
        settings.setHintBarStyle(HintBarStyle.FULL)
        val viewModel = SettingsViewModel(settings, access)
        advanceUntilIdle()

        viewModel.adjustGridColumns(-1)
        viewModel.adjustSlideshowSeconds(-1)
        viewModel.adjustSort(-1)
        viewModel.adjustFilter(-1)
        viewModel.adjustHintBarStyle(-1)
        advanceUntilIdle()

        assertEquals(3, viewModel.state.value.gridColumns)
        assertEquals(10, viewModel.state.value.slideshowSeconds)
        assertEquals(SortOrder.NAME, viewModel.state.value.sort)
        assertEquals(MediaFilter.VIDEOS, viewModel.state.value.filter)
        assertEquals(HintBarStyle.OFF, viewModel.state.value.hintBarStyle)
    }

    @Test
    fun accessFollowsTheSharedStore() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val access = AccessStateStore()
        val viewModel = SettingsViewModel(settings, access)
        assertEquals(AccessState.NotRequested, viewModel.state.value.access)

        access.update(AccessState.Partial)
        advanceUntilIdle()
        assertEquals(AccessState.Partial, viewModel.state.value.access)

        access.update(AccessState.Denied)
        advanceUntilIdle()
        assertEquals(AccessState.Denied, viewModel.state.value.access)

        access.update(AccessState.Full)
        advanceUntilIdle()
        assertEquals(AccessState.Full, viewModel.state.value.access)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(SettingsUiState())
    private var closeCalls = 0
    private var requestAccessCalls = 0
    private var openSettingsCalls = 0
    private val adjustments = mutableListOf<String>()

    private fun setScreen(initial: SettingsUiState = SettingsUiState()) {
        state = initial
        composeRule.setContent {
            GalleryTheme {
                SettingsScreen(
                    state = state,
                    callbacks = SettingsCallbacks(
                        onAdjustGridColumns = { delta ->
                            adjustments += "columns:$delta"
                            state = state.copy(
                                gridColumns = if (state.gridColumns == 3) 2 else 3,
                            )
                        },
                        onAdjustSlideshow = { delta ->
                            adjustments += "slideshow:$delta"
                            state = state.copy(
                                slideshowSeconds = when {
                                    delta < 0 && state.slideshowSeconds == 3 -> 10
                                    delta < 0 -> 3
                                    state.slideshowSeconds == 10 -> 3
                                    else -> 10
                                },
                            )
                        },
                        onAdjustSort = { delta ->
                            adjustments += "sort:$delta"
                            state = state.copy(
                                sort = if (delta < 0) state.sort.previous() else state.sort.next(),
                            )
                        },
                        onAdjustFilter = { delta ->
                            adjustments += "filter:$delta"
                            state = state.copy(
                                filter = if (delta < 0) {
                                    state.filter.previous()
                                } else {
                                    state.filter.next()
                                },
                            )
                        },
                        onAdjustHintBar = { delta ->
                            adjustments += "hint:$delta"
                            state = state.copy(
                                hintBarStyle = if (delta < 0) {
                                    state.hintBarStyle.previous()
                                } else {
                                    state.hintBarStyle.next()
                                },
                            )
                        },
                        onRequestAccess = { requestAccessCalls++ },
                        onOpenSettings = { openSettingsCalls++ },
                        onClose = { closeCalls++ },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun allRowsShowTheirCurrentValues() {
        setScreen()

        fun down() {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }

        composeRule.onNodeWithText("Grid columns", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hint-◀▶").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()

        down()
        composeRule.onNodeWithText("Slideshow interval", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("5 s", substring = true).assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Sort", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Newest first", substring = true).assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Filter", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("All", substring = true).assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Hint bar", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Full", substring = true).assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Photo & video access", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Not requested", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        down()
        composeRule.onNodeWithText("Open app settings", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        down()
        composeRule.onNodeWithText("About", substring = true).assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Privacy", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Photos and videos stay on this device.", substring = true)
            .assertIsDisplayed()

        down()
        composeRule.onNodeWithText("Version", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(BuildConfig.VERSION_NAME, substring = true).assertIsDisplayed()
    }

    @Test
    fun rightAndOkCycleTheSelectedValueAndLeftGoesBack() {
        setScreen()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(2, state.gridColumns) }
        composeRule.runOnIdle { assertEquals(listOf("columns:1"), adjustments) }
        composeRule.onNodeWithText("2").assertIsDisplayed()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(3, state.gridColumns) }
        composeRule.onNodeWithText("3").assertIsDisplayed()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionLeft) }
        composeRule.runOnIdle { assertEquals(2, state.gridColumns) }
        composeRule.runOnIdle {
            assertEquals(listOf("columns:1", "columns:1", "columns:-1"), adjustments)
        }

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(10, state.slideshowSeconds) }
    }

    @Test
    fun sortFilterAndHintBarCycleAndPersistInTheState() {
        setScreen()

        repeat(2) {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(SortOrder.OLDEST, state.sort) }

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(MediaFilter.IMAGES, state.filter) }

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(HintBarStyle.COMPACT, state.hintBarStyle) }
        composeRule.onNodeWithText("Compact", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(HintBarStyle.OFF, state.hintBarStyle) }
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(HintBarStyle.FULL, state.hintBarStyle) }
    }

    @Test
    fun partialAccessOffersSelectMoreAndAppSettings() {
        setScreen(SettingsUiState(access = AccessState.Partial))

        repeat(5) {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }
        composeRule.onNodeWithText("Selected items only", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithText("Select more", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Select more", substring = true).performClick()
        composeRule.runOnIdle { assertEquals(1, requestAccessCalls) }

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithText("Open app settings", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open app settings", substring = true).performClick()
        composeRule.runOnIdle { assertEquals(1, openSettingsCalls) }
    }

    @Test
    fun deniedAndNotRequestedOfferAppSettingsOnly() {
        setScreen(SettingsUiState(access = AccessState.Denied))
        repeat(5) {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }
        composeRule.onNodeWithText("No access", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Select more", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithText("Open app settings", substring = true).assertIsDisplayed()

        state = SettingsUiState(access = AccessState.NotRequested)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Not requested", substring = true).assertIsDisplayed()
    }

    @Test
    fun fullAccessShowsTheStateWithoutDeadActionRows() {
        setScreen(SettingsUiState(access = AccessState.Full))
        repeat(5) {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }

        composeRule.onNodeWithText("Full access", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open app settings", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Select more", substring = true).assertDoesNotExist()
    }

    @Test
    fun accessRowsRunOnOkAndHideTheHintBar() {
        setScreen(SettingsUiState(access = AccessState.Partial))

        repeat(5) {
            composeRule.onNodeWithTag("settings-list")
                .performKeyInput { pressKey(Key.DirectionDown) }
        }
        // Access detail row: read-only, no non-obvious shortcuts.
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
        composeRule.onNodeWithTag("settings-list").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(1, requestAccessCalls) }
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }
}
