package com.crowleysimon.gallery.ui.screens.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.crowleysimon.gallery.testing.robots.settings.SettingsRobot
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
    val robot = SettingsRobot()

    private var state by mutableStateOf(SettingsUiState())
    private var closeCalls = 0
    private var requestAccessCalls = 0
    private var openSettingsCalls = 0
    private val adjustments = mutableListOf<String>()

    private fun setScreen(initial: SettingsUiState = SettingsUiState()) {
        state = initial
        robot.show {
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
    }

    @Test
    fun allRowsShowTheirCurrentValues() {
        setScreen()

        robot.assertRowDisplayed("Grid columns")
        robot.assertAdjustmentHintExists()
        robot.assertOkHintAbsent()
        robot.assertBackHintAbsent()

        robot.moveDown()
        robot.assertRowDisplayed("Slideshow interval")
        robot.assertRowDisplayed("5 s")

        robot.moveDown()
        robot.assertRowDisplayed("Sort")
        robot.assertRowDisplayed("Newest first")

        robot.moveDown()
        robot.assertRowDisplayed("Filter")
        robot.assertRowDisplayed("All")

        robot.moveDown()
        robot.assertRowDisplayed("Hint bar")
        robot.assertRowDisplayed("Full")

        robot.moveDown()
        robot.assertRowDisplayed("Photo & video access")
        robot.assertRowDisplayed("Not requested")
        robot.assertHintBarAbsent()

        robot.moveDown()
        robot.assertRowDisplayed("Open app settings")
        robot.assertHintBarAbsent()

        robot.moveDown()
        robot.assertRowDisplayed("About")

        robot.moveDown()
        robot.assertRowDisplayed("Privacy")
        robot.assertRowDisplayed("Photos and videos stay on this device.")

        robot.moveDown()
        robot.assertRowDisplayed("Version")
        robot.assertRowDisplayed(BuildConfig.VERSION_NAME)
    }

    @Test
    fun rightAndOkCycleTheSelectedValueAndLeftGoesBack() {
        setScreen()

        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(2, state.gridColumns) }
        robot.onIdle { assertEquals(listOf("columns:1"), adjustments) }
        robot.assertExactValueDisplayed("2")

        robot.adjustSelectedWithOk()
        robot.onIdle { assertEquals(3, state.gridColumns) }
        robot.assertExactValueDisplayed("3")

        robot.adjustSelectedLeft()
        robot.onIdle { assertEquals(2, state.gridColumns) }
        robot.onIdle {
            assertEquals(listOf("columns:1", "columns:1", "columns:-1"), adjustments)
        }

        robot.moveDown()
        robot.adjustSelectedWithOk()
        robot.onIdle { assertEquals(10, state.slideshowSeconds) }
    }

    @Test
    fun sortFilterAndHintBarCycleAndPersistInTheState() {
        setScreen()

        repeat(2) {
            robot.moveDown()
        }
        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(SortOrder.OLDEST, state.sort) }

        robot.moveDown()
        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(MediaFilter.IMAGES, state.filter) }

        robot.moveDown()
        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(HintBarStyle.COMPACT, state.hintBarStyle) }
        robot.assertRowDisplayed("Compact")

        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(HintBarStyle.OFF, state.hintBarStyle) }
        robot.adjustSelectedRight()
        robot.onIdle { assertEquals(HintBarStyle.FULL, state.hintBarStyle) }
    }

    @Test
    fun partialAccessOffersSelectMoreAndAppSettings() {
        setScreen(SettingsUiState(access = AccessState.Partial))

        repeat(5) {
            robot.moveDown()
        }
        robot.assertRowDisplayed("Selected items only")

        robot.moveDown()
        robot.assertRowDisplayed("Select more")
        robot.clickSelectMore()
        robot.onIdle { assertEquals(1, requestAccessCalls) }

        robot.moveDown()
        robot.assertRowDisplayed("Open app settings")
        robot.clickOpenAppSettings()
        robot.onIdle { assertEquals(1, openSettingsCalls) }
    }

    @Test
    fun deniedAndNotRequestedOfferAppSettingsOnly() {
        setScreen(SettingsUiState(access = AccessState.Denied))
        repeat(5) {
            robot.moveDown()
        }
        robot.assertRowDisplayed("No access")
        robot.assertSelectMoreAbsent()

        robot.moveDown()
        robot.assertRowDisplayed("Open app settings")

        state = SettingsUiState(access = AccessState.NotRequested)
        robot.waitForIdle()
        robot.assertRowDisplayed("Not requested")
    }

    @Test
    fun fullAccessShowsTheStateWithoutDeadActionRows() {
        setScreen(SettingsUiState(access = AccessState.Full))
        repeat(5) {
            robot.moveDown()
        }

        robot.assertRowDisplayed("Full access")
        robot.assertOpenAppSettingsAbsent()
        robot.assertSelectMoreAbsent()
    }

    @Test
    fun accessRowsRunOnOkAndHideTheHintBar() {
        setScreen(SettingsUiState(access = AccessState.Partial))

        repeat(5) {
            robot.moveDown()
        }
        // Access detail row: read-only, no non-obvious shortcuts.
        robot.assertHintBarAbsent()

        robot.moveDown()
        robot.assertHintBarAbsent()
        robot.adjustSelectedWithOk()
        robot.onIdle { assertEquals(1, requestAccessCalls) }
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        robot.pressBack()
        assertEquals(1, closeCalls)
        robot.assertBackHintAbsent()
    }
}
