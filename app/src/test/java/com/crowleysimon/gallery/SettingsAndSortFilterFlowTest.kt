package com.crowleysimon.gallery

import android.view.KeyEvent
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 end-to-end tests for Sort & filter and Settings:
 * - Filtering by Videos, Images, and All updates the Photos grid live.
 * - Changing sort order reorders grid items and persists across recreation.
 * - Adjusting grid columns changes D-pad Down stride on the grid and persists.
 * - Adjusting slideshow interval and hint bar style persists in DataStore and
 *   updates the live UI.
 * - Access status row reflects Full vs Partial access accurately.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SettingsAndSortFilterFlowTest : FlowTestBase() {

    @Test
    fun sortFilterVideosImagesAndAllUpdateThePhotosGridLive() {
        awaitCount(8)

        // Open Sort & filter via Actions (`*` -> `7`).
        key(KeyEvent.KEYCODE_STAR)
        awaitText("7 Sort & filter")
        key(KeyEvent.KEYCODE_7)
        // Origin: Actions (never renders "Newest first").
        awaitText(str(R.string.sort_newest))
        awaitText(str(R.string.filter_all))

        // Down to Filter row; Right once -> Images (7 items).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.filter_images))

        // Right again -> Videos (only flamingo.mp4).
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.filter_videos))

        pressBack()
        awaitCount(1)

        // Opening the sole video lands on flamingo.mp4.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("flamingo.mp4")
        pressBack()
        awaitCount(1)

        // Restore Filter to All via Sort & filter (video Actions has no Slideshow,
        // so rows are: 1 Favorite, 2 Share, 3 Delete, 4 Details, 5 Select,
        // 6 Sort & filter, 7 Settings).
        key(KeyEvent.KEYCODE_STAR)
        awaitText("6 Sort & filter")
        key(KeyEvent.KEYCODE_6)
        awaitText(str(R.string.filter_videos))

        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.filter_all))

        pressBack()
        awaitCount(8)
        assertEquals(MediaFilter.ALL, runBlocking { settings.filter.first() })
    }

    @Test
    fun sortOrderChangeReordersTheGridAndPersistsAcrossRecreation() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_STAR)
        awaitText("7 Sort & filter")
        key(KeyEvent.KEYCODE_7)
        awaitText(str(R.string.sort_newest))

        // Right on Sort row changes Newest first -> Oldest first.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.sort_oldest))

        pressBack()
        awaitCount(8)

        // Recreate the activity to verify DataStore persistence.
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        awaitCount(8)
        assertEquals(SortOrder.OLDEST, runBlocking { settings.sort.first() })

        // Focus stays on alpaca.jpg across sort changes, which is now the LAST
        // item under Oldest first (unicorn -> ... -> banana -> alpaca). Opening
        // the viewer and paging Left reaches banana.jpg, whereas under Newest
        // first alpaca.jpg was index 0 and Left stayed on alpaca.jpg.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")
        key(KeyEvent.KEYCODE_DPAD_LEFT)
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")
    }

    @Test
    fun settingsGridColumnsChangesNavigationStrideAndPersistsAcrossRecreation() {
        awaitCount(8)

        openSettingsFromGrid()
        // Row 0 is Grid columns (default "3").
        awaitText("1 ${str(R.string.settings_grid_columns)}")
        awaitText("3")

        // Right toggles 3 -> 2 columns.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("2")
        composeRule.waitUntil(5_000) { runBlocking { settings.gridColumns.first() } == 2 }

        pressBack()
        awaitCount(8)

        // With 2 columns, Down from index 0 (alpaca) lands on index 2 (cactus),
        // not index 3 (dolphin).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("cactus.jpg")
        awaitNoText("dolphin.jpg")

        pressBack()
        awaitCount(8)

        // Recreate and confirm Settings still reports 2 columns.
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        awaitCount(8)

        openSettingsFromGrid()
        awaitText("2")
        assertEquals(2, runBlocking { settings.gridColumns.first() })
    }

    @Test
    fun settingsSlideshowIntervalAndHintBarStylePersistAndHideHintsWhenOff() {
        awaitCount(8)

        openSettingsFromGrid()
        awaitText("6 ${str(R.string.settings_access)}")
        awaitText(str(R.string.access_full))

        // Row 1: Slideshow interval (5 s -> 10 s).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitText("5 s")
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("10 s")

        // Row 2: Sort, Row 3: Filter, Row 4: Hint bar (Full -> Compact -> Off).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitText(str(R.string.hint_bar_full))

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.hint_bar_compact))
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.hint_bar_off))

        composeRule.waitUntil(5_000) {
            runBlocking {
                settings.slideshowSeconds.first() == 10 &&
                    settings.hintBarStyle.first() == HintBarStyle.OFF
            }
        }

        // Return to Photos: with Hint bar Off, the grid's "Actions" / "Search"
        // hint bar labels are suppressed.
        pressBack()
        awaitCount(8)
        awaitNoText(str(R.string.hint_actions))
        awaitNoText(str(R.string.title_search))
    }

    private fun openSettingsFromGrid() {
        key(KeyEvent.KEYCODE_STAR)
        awaitText("8 Settings")
        key(KeyEvent.KEYCODE_8)
        // Origin: Actions (never renders "Grid columns").
        awaitText("1 ${str(R.string.settings_grid_columns)}")
    }
}

/**
 * Verifies Settings under Partial access surfaces the selected-only status and
 * the "Select more" / "Open app settings" recovery actions.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class PartialAccessSettingsFlowTest : FlowTestBase(FlowAccess.Partial) {

    @Test
    fun settingsShowsPartialAccessStatusAndRecoveryActions() {
        awaitText(str(R.string.root_partial_banner))

        key(KeyEvent.KEYCODE_STAR)
        awaitText("8 Settings")
        key(KeyEvent.KEYCODE_8)

        awaitText("1 ${str(R.string.settings_grid_columns)}")
        awaitText(str(R.string.access_partial))
        awaitText("7 ${str(R.string.settings_select_more)}")
        awaitText("8 ${str(R.string.settings_open_app_settings)}")
    }
}
