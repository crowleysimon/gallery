package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The family's gold-standard tier: the real `MainActivity`, the real D-pad and
 * global-key path, the real Hilt graph, real Room and a real DataStore.
 *
 * Every wait names text that only the destination screen renders: the grid's
 * "8 items" subtitle is absent from a viewer, the viewer header shows a single
 * item name the grid never renders as text, and menu rows carry their
 * production number prefix ("2 Favorite", "1 unicorn.jpg").
 *
 * Two harness limits are explicit rather than hidden:
 *  - No system delete dialog is rendered under Robolectric. The REAL
 *    `StartIntentSenderForResult` launch is recorded (`ShadowActivity`), and
 *    the user's answer is delivered through the same
 *    `ComponentActivity.onActivityResult` path production's callback is
 *    registered on. Everything after the dialog — coordinator, ViewModels,
 *    Room, refresh — is real.
 *  - A dialog window is a separate Compose window that `Activity.dispatchKeyEvent`
 *    cannot reach (family §6). The selection menu is therefore opened with the
 *    real Call key and its Delete row is tapped; every non-dialog step in the
 *    flow is the hardware key path.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryFlowTest : FlowTestBase() {

    // ------------------------------------------------------------ browse/viewer

    @Test
    fun browseOpensTheViewerRightPagesToTheNextItemAndBackReturnsToTheGrid() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")

        pressBack()
        awaitCount(8)
        // The grid renders names as content descriptions, not Text; assert the
        // tile is actually back rather than waiting for a name that was never
        // "text" on either screen.
        composeRule.onNodeWithContentDescription("banana.jpg").assertExists()
    }

    // ------------------------------------------------------------------ search

    @Test
    fun hashSearchOpensTheTypedNameInTheViewer() {
        awaitCount(8)

        key(KeyEvent.KEYCODE_POUND)
        // "Query" is the search field's label; no other screen renders it.
        awaitText("Query")

        typeText("unicorn")
        // The result row carries the production number prefix.
        awaitText("1 unicorn.jpg")

        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitText("unicorn.jpg")
        awaitNoText("1 unicorn.jpg")
    }

    @Test
    fun hashInTheViewerOpensSearchInsteadOfRotating() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        // `#` is Search on every Gallery screen, including the viewer. Without
        // that, it rotates the photo and no search screen (with its "Query"
        // field) ever appears.
        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
    }

    @Test
    fun searchFromTheViewerReturnsToTheCurrentPhoto() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("banana.jpg")

        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
        pressBack()

        // Search sits above a viewer pinned to the item the user was actually
        // looking at, not the one this route originally opened.
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")
    }

    // --------------------------------------------------------------- favorites

    @Test
    fun favoriteFromActionsAppearsOnTheFavoritesTabAndOpensThere() {
        awaitCount(8)

        // `*` on the grid is Actions; "2 Favorite" is a row only that route renders.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Favorite")
        key(KeyEvent.KEYCODE_2)

        awaitCount(8)
        openFavoritesTab()

        // Favorites renders "1 item"; Photos renders "8 items", so this wait
        // cannot be satisfied before the tab actually switched.
        awaitCount(1)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")
    }

    @Test
    fun fullAccessPrunesADanglingFavoriteOnlyWhenTheBatchIsVerifiable() {
        awaitCount(8)
        seedFavorite(itemUri(0))
        seedFavorite(DANGLING_URI)

        openFavoritesTab()

        // One resolvable row makes the batch verifiable; the dangling row is
        // pruned while the real favorite stays.
        awaitCount(1)
        composeRule.waitUntil(5_000) { favoriteCount() == 1 }
        assertTrue(kotlinx.coroutines.runBlocking { favoriteDao.contains(itemUri(0)) })
    }

    @Test
    fun fullAccessPrunesAConfirmedMissingOnlyFavoriteBatch() {
        awaitCount(8)
        seedFavorite(DANGLING_URI)

        openFavoritesTab()

        // A typed, empty-but-successful lookup confirms this exact URI is
        // dangling. This differs from Unavailable, which retains the row.
        awaitText(str(R.string.favorites_empty))
        composeRule.waitUntil(5_000) { favoriteCount() == 0 }
        assertEquals(0, favoriteCount())
    }

    // ------------------------------------------------------------------- delete

    @Test
    fun deniedDeleteKeepsTheSelectedItem() {
        awaitCount(8)
        enterSelectionOnFirstItem()

        openSelectionDelete()
        awaitDeleteConsentLaunched()
        respondToDeleteConsent(approved = false)

        awaitText(str(R.string.delete_denied))
        awaitContains("1 selected")

        pressBack()
        awaitCount(8)
    }

    @Test
    fun approvedDeleteRemovesTheItemAndRefreshesTheGrid() {
        awaitCount(8)
        // Subscribe before the request: the coordinators result flow is where
        // "approved" must be proved, not the fake source's change emission.
        val deleteResults = recordDeleteResults()
        val deleted = itemUri(0)
        enterSelectionOnFirstItem()

        openSelectionDelete()
        awaitDeleteConsentLaunched()

        assertEquals(listOf(deleted), mediaDeleter.requests.last())
        assertEquals(listOf(deleted), deleteCoordinator.pendingUrisForTest())

        // The provider removes the row before the system returns RESULT_OK.
        mediaSource.remove(deleted)
        respondToDeleteConsent(approved = true)

        composeRule.waitUntil(5_000) {
            deleteResults.any { it is DeleteResult.Deleted && deleted in it.uris }
        }
        val approved = deleteResults.filterIsInstance<DeleteResult.Deleted>()
        assertEquals(1, approved.size)
        assertEquals(listOf(deleted), approved.single().uris)
        assertTrue(
            "approval must never surface as Denied/Failed: $deleteResults",
            deleteResults.none { it is DeleteResult.Denied || it is DeleteResult.Failed },
        )
        assertNull(deleteCoordinator.pendingUrisForTest())

        awaitCount(7)

        // Focus moved to the next item, which opens in the viewer.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")
    }

    // ---------------------------------------------------------- process death

    @Test
    fun aPushedViewerSurvivesRecreation() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        recreate()

        awaitText("alpaca.jpg")
        pressBack()
        awaitCount(8)
    }

    @Test
    fun aRecreatedViewerRestoresTheCurrentItemNotTheOpenedItem() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")

        recreate()

        // The route's original screen still names alpaca; the saveable current
        // item must win so recreation lands on banana.
        awaitText("banana.jpg")
        awaitNoText("alpaca.jpg")
    }

    @Test
    fun aPushedActionsRouteSurvivesRecreation() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Favorite")

        recreate()

        awaitText("2 Favorite")
        pressBack()
        awaitCount(8)
    }

    @Test
    fun aPushedDetailsRouteSurvivesRecreation() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Favorite")
        // Row 5 of a single image's menu is Details.
        key(KeyEvent.KEYCODE_5)
        // "Dimensions" is a Details row label; the viewer/grid never render it.
        awaitText("Dimensions")

        recreate()

        awaitText("Dimensions")
        pressBack()
        awaitCount(8)
    }

    // ---------------------------------------------------------------- key hold

    @Test
    fun aHeldOkOnALoadedViewerTogglesChromeOnce() {
        awaitCount(8)
        // A settled press gets us onto the stationary, fully loaded viewer.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        // One frame: DOWN(0), DOWN(1), UP(1). With the initial-press guard the
        // first OK hides the chrome (header + hint bar) and the repeat is
        // swallowed. Without the guard the second toggle shows it again.
        burst(KeyEvent.KEYCODE_DPAD_CENTER, repeats = 1)

        awaitNoText("alpaca.jpg")
        awaitNoText(str(R.string.viewer_hint_item))
    }

    @Test
    fun aHeldCallOnALoadedViewerStartsTheSlideshowOnce() {
        awaitCount(8)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("alpaca.jpg")

        // With the guard the initial Call starts the show and the repeat is
        // swallowed. Without it the second Call stops the show, and the
        // non-slideshow transport advertises Slideshow instead of Next.
        burst(KeyEvent.KEYCODE_CALL, repeats = 1)

        awaitText(str(R.string.viewer_hint_next))
        composeRule.waitUntilAtLeastOneExists(
            hasText(str(R.string.viewer_hint_stop)),
            5_000,
        )
        awaitNoText(str(R.string.viewer_hint_slideshow))
    }

    @Test
    fun heldDirectionRepeatsThroughTheGrid() {
        awaitCount(8)

        // One initial press plus one repeat is two Down moves from index 0 on a
        // three-column grid: alpaca -> dolphin -> giraffe. A guarded direction
        // would stop at dolphin; Right/Left wrap inside the row, so Down is the
        // honest probe of repeated navigation.
        held(KeyEvent.KEYCODE_DPAD_DOWN, repeats = 1)
        key(KeyEvent.KEYCODE_DPAD_CENTER)

        awaitText("giraffe.jpg")
        awaitNoText("alpaca.jpg")
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Types through the real Activity path. Hardware letter keys reach the
     * focused `OutlinedTextField`; digits would be consumed by the field's own
     * literal-digit handler, which is a separate production rule.
     */
    private fun typeText(text: String) {
        text.forEach { character ->
            val keyCode = when (character) {
                in 'a'..'z' -> KeyEvent.KEYCODE_A + (character - 'a')
                else -> error("only lower-case letters are used by this test: $character")
            }
            key(keyCode)
        }
    }

    private fun openFavoritesTab() {
        // Grid -> tab strip, then Photos -> Albums -> Favorites. The entry
        // focus after a tab switch is the strip, so both Rights land.
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    private fun enterSelectionOnFirstItem() {
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Favorite")
        // Row 6 of a single image's menu is Select.
        key(KeyEvent.KEYCODE_6)
        awaitContains("1 selected")
    }

    private fun openSelectionDelete() {
        // Call opens the selection actions dialog; Delete is its second row.
        key(KeyEvent.KEYCODE_CALL)
        composeRule.waitUntilAtLeastOneExists(hasText("2 Delete"), 5_000)
        composeRule.onNodeWithText("2 Delete").performClick()
        composeRule.waitForIdle()
    }

    private fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }

    private companion object {
        const val DANGLING_URI = "content://media/external/images/media/999"
    }
}

/**
 * Partial access must be granted before `MainActivity` launches, so it gets its
 * own class rather than a per-test grant in `@Before` (which would race the
 * first `onResume` and briefly show onboarding).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryPartialAccessFlowTest : FlowTestBase(FlowAccess.Partial) {

    @Test
    fun thePartialBannerAppearsAndOkRequestsMoreAccess() {
        // This text is rendered only while the app holds selected-only access.
        awaitText(str(R.string.root_partial_banner))
        assertEquals(com.crowleysimon.gallery.data.AccessState.Partial, currentAccess())

        // Grid -> banner. The grid's "# Search" hint disappears once the banner
        // takes focus, confirming the move before OK.
        key(KeyEvent.KEYCODE_DPAD_UP)
        awaitNoText(str(R.string.title_search))
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()
        key(KeyEvent.KEYCODE_DPAD_CENTER)

        composeRule.waitUntil(5_000) {
            lastRequestedPermissions().toSet() == AccessChecker.permissions.toSet()
        }
    }

    @Test
    fun partialAccessKeepsADanglingFavoriteThatFullAccessWouldPrune() {
        awaitText(str(R.string.root_partial_banner))
        val kept = itemUri(0)
        seedFavorite(kept, addedAtEpochSec = 1_792_490_400L)
        seedFavorite(DANGLING_URI, addedAtEpochSec = 1_792_486_800L)

        openFavoritesTab()

        // The resolvable row is listed; the missing one stays in Room because
        // under partial access a missing URI may simply be unselected.
        awaitCount(1)
        assertEquals(2, favoriteCount())
    }

    private fun openFavoritesTab() {
        // Grid -> banner -> strip under partial access, then Photos -> Albums
        // -> Favorites. The entry focus after a tab switch is the strip.
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    private companion object {
        const val DANGLING_URI = "content://media/external/images/media/998"
    }
}

/**
 * A denied start is a different first frame: `permissionAsked` must already be
 * true in the real DataStore or the root would honestly show onboarding.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class GalleryDeniedAccessFlowTest : FlowTestBase(FlowAccess.Denied) {

    @Test
    fun deniedThenGrantedReachesTheGrid() {
        // The recovery copy, not the first-run onboarding copy.
        awaitText(str(R.string.permission_denied_title))
        assertEquals(com.crowleysimon.gallery.data.AccessState.Denied, currentAccess())

        grantFullAccess()

        awaitCount(8)
        awaitNoText(str(R.string.permission_denied_title))
    }
}
