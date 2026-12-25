package com.crowleysimon.gallery.ui.screens.sortfilter

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.robots.settings.SortFilterRobot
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
class SortFilterTest {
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
    fun everyChoiceCyclesForwardAndBackward() {
        assertEquals(SortOrder.OLDEST, SortOrder.NEWEST.next())
        assertEquals(SortOrder.NAME, SortOrder.OLDEST.next())
        assertEquals(SortOrder.NEWEST, SortOrder.NAME.next())
        assertEquals(SortOrder.NAME, SortOrder.NEWEST.previous())
        assertEquals(MediaFilter.IMAGES, MediaFilter.ALL.next())
        assertEquals(MediaFilter.VIDEOS, MediaFilter.IMAGES.next())
        assertEquals(MediaFilter.ALL, MediaFilter.VIDEOS.next())
        assertEquals(MediaFilter.VIDEOS, MediaFilter.ALL.previous())
    }

    @Test
    fun changingChoicesPersistsThroughTheStore() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val viewModel = SortFilterViewModel(settings)
        advanceUntilIdle()

        viewModel.adjustSort(1)
        viewModel.adjustSort(1)
        viewModel.adjustFilter(1)
        advanceUntilIdle()

        assertEquals(SortOrder.NAME, viewModel.state.value.sort)
        assertEquals(MediaFilter.IMAGES, viewModel.state.value.filter)
        assertEquals(SortOrder.NAME, settings.sort.first())
        assertEquals(MediaFilter.IMAGES, settings.filter.first())
    }

    @Test
    fun rapidAdjustmentsKeepTheLatestValueEvenIfOlderWritesEmit() =
        runTest(main.testDispatcher) {
            val settings = newSettings()
            val viewModel = SortFilterViewModel(settings)
            advanceUntilIdle()

            // NEWEST -> OLDEST -> NAME -> NEWEST. A stale OLDEST or NAME
            // emission must not drag the state back.
            viewModel.adjustSort(1)
            viewModel.adjustSort(1)
            viewModel.adjustSort(1)
            advanceUntilIdle()

            assertEquals(SortOrder.NEWEST, viewModel.state.value.sort)
            assertEquals(SortOrder.NEWEST, settings.sort.first())
        }

    @Test
    fun theValuesFollowTheStoreWhenItChangesElsewhere() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val viewModel = SortFilterViewModel(settings)
        advanceUntilIdle()

        settings.setSort(SortOrder.OLDEST)
        settings.setFilter(MediaFilter.VIDEOS)
        advanceUntilIdle()

        assertEquals(SortOrder.OLDEST, viewModel.state.value.sort)
        assertEquals(MediaFilter.VIDEOS, viewModel.state.value.filter)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SortFilterScreenTest {
    @get:Rule
    val robot = SortFilterRobot()

    private var state by mutableStateOf(SortFilterUiState())
    private var closeCalls = 0
    private val sortAdjustments = mutableListOf<Int>()
    private val filterAdjustments = mutableListOf<Int>()

    private fun setScreen(initial: SortFilterUiState = SortFilterUiState()) {
        state = initial
        robot.show {
            GalleryTheme {
                SortFilterScreen(
                    state = state,
                    callbacks = SortFilterCallbacks(
                        onAdjustSort = { delta ->
                            sortAdjustments += delta
                            state = state.copy(
                                sort = if (delta > 0) state.sort.next() else state.sort.previous(),
                            )
                        },
                        onAdjustFilter = { delta ->
                            filterAdjustments += delta
                            state = state.copy(
                                filter = if (delta > 0) {
                                    state.filter.next()
                                } else {
                                    state.filter.previous()
                                },
                            )
                        },
                        onClose = { closeCalls++ },
                    ),
                )
            }
        }
    }

    @Test
    fun theTwoRowsShowTheirCurrentValuesAndTheHintsAreHonest() {
        setScreen()

        robot.assertRowDisplayed("Sort")
        robot.assertValueDisplayed("Newest first")
        robot.assertRowDisplayed("Filter")
        robot.assertValueDisplayed("All")
        robot.assertPickerFocused()
        robot.assertAdjustmentHintExists()
        robot.assertOkHintAbsent()
        robot.assertBackHintAbsent()
    }

    @Test
    fun leftAndRightAdjustTheSelectedRowAndOkCyclesIt() {
        setScreen()

        robot.adjustSelectedRight()
        robot.onIdle {
            assertEquals(listOf(1), sortAdjustments)
            assertEquals("Oldest first", state.sort.display())
        }
        robot.assertValueDisplayed("Oldest first")

        robot.adjustSelectedWithOk()
        robot.onIdle {
            assertEquals(listOf(1, 1), sortAdjustments)
            assertEquals(SortOrder.NAME, state.sort)
        }

        robot.adjustSelectedLeft()
        robot.onIdle { assertEquals(listOf(1, 1, -1), sortAdjustments) }

        robot.moveDown()
        robot.adjustSelectedRight()
        robot.onIdle {
            assertEquals(listOf(1), filterAdjustments)
            assertEquals(MediaFilter.IMAGES, state.filter)
        }
        robot.assertValueDisplayed("Images")
    }

    @Test
    fun theValueHintAlsoAdjustsForTouch() {
        setScreen()

        robot.clickValueHint()
        robot.onIdle { assertEquals(listOf(1), sortAdjustments) }
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        robot.pressBack()
        assertEquals(1, closeCalls)
        robot.assertBackHintAbsent()
    }

    private fun SortOrder.display(): String = when (this) {
        SortOrder.NEWEST -> "Newest first"
        SortOrder.OLDEST -> "Oldest first"
        SortOrder.NAME -> "Name"
    }
}
