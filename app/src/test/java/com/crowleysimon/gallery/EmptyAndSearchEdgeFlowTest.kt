package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.activity.AccessRobot
import com.crowleysimon.gallery.testing.robots.activity.AlbumsRobot
import com.crowleysimon.gallery.testing.robots.activity.DetailsRobot
import com.crowleysimon.gallery.testing.robots.activity.FavoritesRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.SearchRobot
import com.crowleysimon.gallery.testing.robots.activity.SettingsRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 end-to-end tests for Search edge cases (no matches, Details from
 * results, digit shortcut open, Back focus transitions) and Favorites
 * unfavoriting back to the empty state.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class SearchAndFavoritesEdgeFlowTest : FlowTestBase() {
    private val grid by lazy { GalleryGridRobot(this) }
    private val search by lazy { SearchRobot(this) }
    private val details by lazy { DetailsRobot(this) }
    private val viewer by lazy { ViewerRobot(this) }
    private val favorites by lazy { FavoritesRobot(this) }
    private val actions by lazy { MediaActionsRobot(this) }

    @Test
    fun searchNoMatchesThenMatchOpensDetailsAndBackReturnsFieldThenCloses() {
        grid.awaitItems(8)

        grid.openSearch()
        search.awaitOpen()
        search.awaitHint(str(R.string.search_start))

        // Unmatched query displays "No matches".
        search.typeUsingHardwareKeyboard("zzz")
        search.awaitHint(str(R.string.search_empty))

        // Back from empty field closes Search; reopen fresh for a matching query.
        search.close()
        grid.awaitItems(8)

        grid.openSearch()
        search.awaitOpen()
        search.typeUsingHardwareKeyboard("eagle")
        search.awaitSingleResult("eagle.jpg")

        // Down moves focus to results; Back from results returns focus to field.
        search.focusResults()
        search.awaitHint(str(R.string.hint_field))
        search.close()
        search.awaitHint(str(R.string.hint_results))

        // Down again to results; `*` opens Details for eagle.jpg.
        search.focusResults()
        search.openFocusedResultDetails()
        // Origin: Search (never renders "Dimensions").
        details.awaitOpen()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("eagle.jpg").fetchSemanticsNodes().size == 2
        }

        // Back from Details returns to Search (focus restored to field);
        // Back again closes Search back to Photos.
        details.close()
        search.awaitSingleResult("eagle.jpg")
        search.close()
        grid.awaitItems(8)
    }

    @Test
    fun searchDigitShortcutOpensResultDirectlyInViewer() {
        grid.awaitItems(8)

        grid.openSearch()
        search.awaitOpen()
        search.typeUsingHardwareKeyboard("cactus")
        search.awaitSingleResult("cactus.jpg")

        // Move focus to results and press digit `1` to open directly.
        search.focusResults()
        search.openFirstResultWithDigit()

        viewer.awaitItem("cactus.jpg")
        search.awaitResultGone("1 cactus.jpg")
    }

    @Test
    fun favoritesTabUnfavoriteViaActionsShowsEmptyState() {
        grid.awaitItems(8)
        seedFavorite(itemUri(0))

        // Switch Photos -> Albums -> Favorites.
        favorites.openFromGrid()
        favorites.awaitItems(1)

        // Enter Favorites grid and open Actions (`*`).
        // Favorites hides Select and Sort & filter, so: 1 Slideshow, 2 Unfavorite.
        favorites.focusFirstItem()
        favorites.openActions()
        actions.awaitOption("2 Unfavorite")
        actions.awaitOptionGone("Sort & filter")

        actions.unfavoriteFocusedItem()

        favorites.awaitEmpty(str(R.string.favorites_empty))
        favorites.awaitStoredCount(0, ::favoriteCount)
    }
}

/**
 * Layer-4 end-to-end tests with an empty media library: verifies empty states
 * on Photos, Albums, and Favorites, and confirms `*` still reaches global
 * Sort & filter / Settings routes so an empty library or filter never dead-ends.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryEmptyLibraryFlowTest : FlowTestBase(seed = emptyList()) {
    private val grid by lazy { GalleryGridRobot(this) }
    private val albums by lazy { AlbumsRobot(this) }
    private val favorites by lazy { FavoritesRobot(this) }
    private val actions by lazy { MediaActionsRobot(this) }
    private val settingsScreen by lazy { SettingsRobot(this) }

    @Test
    fun emptyLibraryShowsEmptyStatesAndStarStillReachesGlobalActions() {
        // Photos tab empty state.
        grid.awaitEmpty(str(R.string.photos_empty))

        // `*` on empty Photos offers Sort & filter and Settings, never Favorite/Delete.
        grid.openActions()
        actions.awaitOption("1 Sort & filter")
        actions.awaitOption("2 Settings")
        actions.awaitOptionGone("Favorite")
        actions.awaitOptionGone("Delete")

        // Open Settings from empty Actions and return to empty Photos.
        actions.openSettings(KeyEvent.KEYCODE_2)
        settingsScreen.awaitLabel("1 ${str(R.string.settings_grid_columns)}")
        settingsScreen.close()
        grid.awaitEmpty(str(R.string.photos_empty))

        // Switch to Albums tab -> empty albums state.
        albums.openFromGrid()
        albums.awaitEmpty(str(R.string.albums_empty))

        // Switch to Favorites tab -> empty favorites state; `*` offers only Settings.
        favorites.openFromAlbums()
        favorites.awaitEmpty(str(R.string.favorites_empty))
        favorites.focusFirstItem()
        favorites.openActions()
        actions.awaitOption("1 Settings")
        actions.awaitOptionGone("Sort & filter")
        actions.dismiss()
        favorites.awaitEmpty(str(R.string.favorites_empty))
    }
}

/**
 * Layer-4 end-to-end test for first-run onboarding (`AccessState.NotRequested`):
 * OK requests media permissions and granting full access transitions to Photos.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryOnboardingFlowTest : FlowTestBase(FlowAccess.NotRequested) {
    private val grid by lazy { GalleryGridRobot(this) }
    private val access by lazy { AccessRobot(this) }

    @Test
    fun firstRunOnboardingRequestsPermissionsAndGrantingEntersPhotosGrid() {
        access.awaitOnboardingTitle(str(R.string.permission_not_requested_title))
        assertEquals(AccessState.NotRequested, currentAccess())

        access.requestAccess()
        access.awaitFullAccessRequest()

        grantFullAccess()

        grid.awaitItems(8)
        access.awaitOnboardingTitleGone(str(R.string.permission_not_requested_title))
    }
}
