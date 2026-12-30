package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.onAllNodesWithText
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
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

    @Test
    fun searchNoMatchesThenMatchOpensDetailsAndBackReturnsFieldThenCloses() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
        awaitText(str(R.string.search_start))

        // Unmatched query displays "No matches".
        typeText("zzz")
        awaitText(str(R.string.search_empty))

        // Back from empty field closes Search; reopen fresh for a matching query.
        pressBack()
        awaitCount(8)

        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
        typeText("eagle")
        awaitText("1 eagle.jpg")

        // Down moves focus to results; Back from results returns focus to field.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        awaitText(str(R.string.hint_field))
        pressBack()
        awaitText(str(R.string.hint_results))

        // Down again to results; `*` opens Details for eagle.jpg.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_STAR)
        // Origin: Search (never renders "Dimensions").
        awaitText("Dimensions")
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("eagle.jpg").fetchSemanticsNodes().size == 2
        }

        // Back from Details returns to Search (focus restored to field);
        // Back again closes Search back to Photos.
        pressBack()
        awaitText("1 eagle.jpg")
        pressBack()
        awaitCount(8)
    }

    @Test
    fun searchDigitShortcutOpensResultDirectlyInViewer() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
        typeText("cactus")
        awaitText("1 cactus.jpg")

        // Move focus to results and press digit `1` to open directly.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_1)

        awaitText("cactus.jpg")
        awaitNoText("1 cactus.jpg")
    }

    @Test
    fun favoritesTabUnfavoriteViaActionsShowsEmptyState() {
        awaitCount(8)
        seedFavorite(itemUri(0))

        // Switch Photos -> Albums -> Favorites.
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitCount(1)

        // Enter Favorites grid and open Actions (`*`).
        // Favorites hides Select and Sort & filter, so: 1 Slideshow, 2 Unfavorite.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Unfavorite")
        awaitNoText("Sort & filter")

        key(KeyEvent.KEYCODE_2)

        awaitText(str(R.string.favorites_empty))
        composeRule.waitUntil(5_000) { favoriteCount() == 0 }
    }

    private fun typeText(text: String) {
        text.forEach { character ->
            val keyCode = when (character) {
                in 'a'..'z' -> KeyEvent.KEYCODE_A + (character - 'a')
                else -> error("only lower-case letters are used by this test: $character")
            }
            key(keyCode)
        }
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

    @Test
    fun emptyLibraryShowsEmptyStatesAndStarStillReachesGlobalActions() {
        // Photos tab empty state.
        awaitText(str(R.string.photos_empty))

        // `*` on empty Photos offers Sort & filter and Settings, never Favorite/Delete.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("1 Sort & filter")
        awaitText("2 Settings")
        awaitNoText("Favorite")
        awaitNoText("Delete")

        // Open Settings from empty Actions and return to empty Photos.
        key(KeyEvent.KEYCODE_2)
        awaitText("1 ${str(R.string.settings_grid_columns)}")
        pressBack()
        awaitText(str(R.string.photos_empty))

        // Switch to Albums tab -> empty albums state.
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.albums_empty))

        // Switch to Favorites tab -> empty favorites state; `*` offers only Settings.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText(str(R.string.favorites_empty))
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_STAR)
        awaitText("1 Settings")
        awaitNoText("Sort & filter")
        pressBack()
        awaitText(str(R.string.favorites_empty))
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

    @Test
    fun firstRunOnboardingRequestsPermissionsAndGrantingEntersPhotosGrid() {
        awaitText(str(R.string.permission_not_requested_title))
        assertEquals(AccessState.NotRequested, currentAccess())

        key(KeyEvent.KEYCODE_DPAD_CENTER)
        composeRule.waitUntil(5_000) {
            lastRequestedPermissions().toSet() == AccessChecker.permissions.toSet()
        }

        grantFullAccess()

        awaitCount(8)
        awaitNoText(str(R.string.permission_not_requested_title))
    }
}
