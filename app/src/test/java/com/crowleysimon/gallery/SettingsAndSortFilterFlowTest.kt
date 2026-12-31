package com.crowleysimon.gallery

import android.view.KeyEvent
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.activity.AccessRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.SettingsRobot
import com.crowleysimon.gallery.testing.robots.activity.SortFilterRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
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
    private val grid by lazy { GalleryGridRobot(this) }
    private val viewer by lazy { ViewerRobot(this) }
    private val actions by lazy { MediaActionsRobot(this) }
    private val sortFilter by lazy { SortFilterRobot(this) }
    private val settingsScreen by lazy { SettingsRobot(this) }

    @Test
    fun sortFilterVideosImagesAndAllUpdateThePhotosGridLive() {
        grid.awaitItems(8)

        // Open Sort & filter via Actions (`*` -> `7`).
        grid.openActions()
        actions.awaitOption("7 Sort & filter")
        actions.openSortAndFilter()
        // Origin: Actions (never renders "Newest first").
        sortFilter.awaitOption(str(R.string.sort_newest))
        sortFilter.awaitOption(str(R.string.filter_all))

        // Down to Filter row; Right once -> Images (7 items).
        sortFilter.moveToFilterRow()
        sortFilter.cycleNext()
        sortFilter.awaitOption(str(R.string.filter_images))

        // Right again -> Videos (only flamingo.mp4).
        sortFilter.cycleNext()
        sortFilter.awaitOption(str(R.string.filter_videos))

        sortFilter.close()
        grid.awaitItems(1)

        // Opening the sole video lands on flamingo.mp4.
        grid.openFocusedItem()
        viewer.awaitItem("flamingo.mp4")
        viewer.close()
        grid.awaitItems(1)

        // Restore Filter to All via Sort & filter (video Actions has no Slideshow,
        // so rows are: 1 Favorite, 2 Share, 3 Delete, 4 Details, 5 Select,
        // 6 Sort & filter, 7 Settings).
        grid.openActions()
        actions.awaitOption("6 Sort & filter")
        actions.openSortAndFilter(KeyEvent.KEYCODE_6)
        sortFilter.awaitOption(str(R.string.filter_videos))

        sortFilter.moveToFilterRow()
        sortFilter.cycleNext()
        sortFilter.awaitOption(str(R.string.filter_all))

        sortFilter.close()
        grid.awaitItems(8)
        assertEquals(MediaFilter.ALL, runBlocking { settings.filter.first() })
    }

    @Test
    fun sortOrderChangeReordersTheGridAndPersistsAcrossRecreation() {
        grid.awaitItems(8)

        grid.openActions()
        actions.awaitOption("7 Sort & filter")
        actions.openSortAndFilter()
        sortFilter.awaitOption(str(R.string.sort_newest))

        // Right on Sort row changes Newest first -> Oldest first.
        sortFilter.cycleNext()
        sortFilter.awaitOption(str(R.string.sort_oldest))

        sortFilter.close()
        grid.awaitItems(8)

        // Recreate the activity to verify DataStore persistence.
        grid.recreate()
        grid.awaitItems(8)
        assertEquals(SortOrder.OLDEST, runBlocking { settings.sort.first() })

        // Focus stays on alpaca.jpg across sort changes, which is now the LAST
        // item under Oldest first (unicorn -> ... -> banana -> alpaca). Opening
        // the viewer and paging Left reaches banana.jpg, whereas under Newest
        // first alpaca.jpg was index 0 and Left stayed on alpaca.jpg.
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")
        viewer.pageLeft()
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")
    }

    @Test
    fun settingsGridColumnsChangesNavigationStrideAndPersistsAcrossRecreation() {
        grid.awaitItems(8)

        openSettingsFromGrid()
        // Row 0 is Grid columns (default "3").
        settingsScreen.awaitLabel("1 ${str(R.string.settings_grid_columns)}")
        settingsScreen.awaitValue("3")

        // Right toggles 3 -> 2 columns.
        settingsScreen.cycleNext()
        settingsScreen.awaitValue("2")
        settingsScreen.awaitPersisted { runBlocking { settings.gridColumns.first() } == 2 }

        settingsScreen.close()
        grid.awaitItems(8)

        // With 2 columns, Down from index 0 (alpaca) lands on index 2 (cactus),
        // not index 3 (dolphin).
        grid.moveDown()
        grid.openFocusedItem()
        viewer.awaitItem("cactus.jpg")
        viewer.awaitItemGone("dolphin.jpg")

        viewer.close()
        grid.awaitItems(8)

        // Recreate and confirm Settings still reports 2 columns.
        grid.recreate()
        grid.awaitItems(8)

        openSettingsFromGrid()
        settingsScreen.awaitValue("2")
        assertEquals(2, runBlocking { settings.gridColumns.first() })
    }

    @Test
    fun settingsSlideshowIntervalAndHintBarStylePersistAndHideHintsWhenOff() {
        grid.awaitItems(8)

        openSettingsFromGrid()
        settingsScreen.awaitLabel("6 ${str(R.string.settings_access)}")
        settingsScreen.awaitValue(str(R.string.access_full))

        // Row 1: Slideshow interval (5 s -> 10 s).
        settingsScreen.moveDown()
        settingsScreen.awaitValue("5 s")
        settingsScreen.cycleNext()
        settingsScreen.awaitValue("10 s")

        // Row 2: Sort, Row 3: Filter, Row 4: Hint bar (Full -> Compact -> Off).
        settingsScreen.moveDown()
        settingsScreen.moveDown()
        settingsScreen.moveDown()
        settingsScreen.awaitValue(str(R.string.hint_bar_full))

        settingsScreen.cycleNext()
        settingsScreen.awaitValue(str(R.string.hint_bar_compact))
        settingsScreen.cycleNext()
        settingsScreen.awaitValue(str(R.string.hint_bar_off))

        settingsScreen.awaitPersisted {
            runBlocking {
                settings.slideshowSeconds.first() == 10 &&
                    settings.hintBarStyle.first() == HintBarStyle.OFF
            }
        }

        // Return to Photos: with Hint bar Off, the grid's "Actions" / "Search"
        // hint bar labels are suppressed.
        settingsScreen.close()
        grid.awaitItems(8)
        grid.awaitHintGone(str(R.string.hint_actions))
        grid.awaitHintGone(str(R.string.title_search))
    }

    private fun openSettingsFromGrid() {
        grid.openActions()
        actions.awaitOption("8 Settings")
        actions.openSettings()
        // Origin: Actions (never renders "Grid columns").
        settingsScreen.awaitLabel("1 ${str(R.string.settings_grid_columns)}")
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
    private val grid by lazy { GalleryGridRobot(this) }
    private val access by lazy { AccessRobot(this) }
    private val actions by lazy { MediaActionsRobot(this) }
    private val settingsScreen by lazy { SettingsRobot(this) }

    @Test
    fun settingsShowsPartialAccessStatusAndRecoveryActions() {
        access.awaitPartialBanner(str(R.string.root_partial_banner))

        grid.openActions()
        actions.awaitOption("8 Settings")
        actions.openSettings()

        settingsScreen.awaitLabel("1 ${str(R.string.settings_grid_columns)}")
        settingsScreen.awaitValue(str(R.string.access_partial))
        settingsScreen.awaitLabel("7 ${str(R.string.settings_select_more)}")
        settingsScreen.awaitLabel("8 ${str(R.string.settings_open_app_settings)}")
    }
}
