package com.crowleysimon.gallery

import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.testing.FlowAccess
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.activity.AccessRobot
import com.crowleysimon.gallery.testing.robots.activity.DetailsRobot
import com.crowleysimon.gallery.testing.robots.activity.FavoritesRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.SearchRobot
import com.crowleysimon.gallery.testing.robots.activity.SelectionRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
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
    private val grid by lazy { GalleryGridRobot(composeRule, this) }
    private val viewer by lazy { ViewerRobot(composeRule, this) }
    private val search by lazy { SearchRobot(composeRule, this) }
    private val favorites by lazy { FavoritesRobot(composeRule, this) }
    private val actions by lazy { MediaActionsRobot(composeRule, this) }
    private val selection by lazy { SelectionRobot(composeRule, this) }
    private val details by lazy { DetailsRobot(composeRule, this) }

    // ------------------------------------------------------------ browse/viewer

    @Test
    fun browseOpensTheViewerRightPagesToTheNextItemAndBackReturnsToTheGrid() {
        grid.awaitItems(8)

        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        viewer.pageRight()
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")

        viewer.close()
        grid.awaitItems(8)
        // The grid renders names as content descriptions, not Text; assert the
        // tile is actually back rather than waiting for a name that was never
        // "text" on either screen.
        grid.assertThumbnailPresent("banana.jpg")
    }

    // ------------------------------------------------------------------ search

    @Test
    fun hashSearchOpensTheTypedNameInTheViewer() {
        grid.awaitItems(8)

        grid.openSearch()
        // "Query" is the search field's label; no other screen renders it.
        search.awaitOpen()

        search.typeUsingHardwareKeyboard("unicorn")
        // The result row carries the production number prefix.
        search.awaitSingleResult("unicorn.jpg")

        search.openFirstResult()

        viewer.awaitItem("unicorn.jpg")
        search.awaitResultGone("1 unicorn.jpg")
    }

    @Test
    fun hashInTheViewerOpensSearchInsteadOfRotating() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        // `#` is Search on every Gallery screen, including the viewer. Without
        // that, it rotates the photo and no search screen (with its "Query"
        // field) ever appears.
        viewer.openSearch()
        search.awaitOpen()
    }

    @Test
    fun searchFromTheViewerReturnsToTheCurrentPhoto() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")
        viewer.pageRight()
        viewer.awaitItem("banana.jpg")

        viewer.openSearch()
        search.awaitOpen()
        search.close()

        // Search sits above a viewer pinned to the item the user was actually
        // looking at, not the one this route originally opened.
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")
    }

    // --------------------------------------------------------------- favorites

    @Test
    fun favoriteFromActionsAppearsOnTheFavoritesTabAndOpensThere() {
        grid.awaitItems(8)

        // `*` on the grid is Actions; "2 Favorite" is a row only that route renders.
        grid.openActions()
        actions.awaitOption("2 Favorite")
        actions.favoriteFocusedItem()

        grid.awaitItems(8)
        // Tab strip, then Photos -> Albums -> Favorites. Both Rights are real keys.
        favorites.openFromGrid()

        // Favorites renders "1 item"; Photos renders "8 items", so this wait
        // cannot be satisfied before the tab actually switched.
        favorites.awaitItems(1)
        favorites.openFirstItem()
        viewer.awaitItem("alpaca.jpg")
    }

    @Test
    fun fullAccessPrunesADanglingFavoriteOnlyWhenTheBatchIsVerifiable() {
        grid.awaitItems(8)
        seedFavorite(itemUri(0))
        seedFavorite(DANGLING_URI)

        favorites.openFromGrid()

        // One resolvable row makes the batch verifiable; the dangling row is
        // pruned while the real favorite stays.
        favorites.awaitItems(1)
        favorites.awaitStoredCount(1, ::favoriteCount)
        assertTrue(kotlinx.coroutines.runBlocking { favoriteDao.contains(itemUri(0)) })
    }

    @Test
    fun fullAccessPrunesAConfirmedMissingOnlyFavoriteBatch() {
        grid.awaitItems(8)
        seedFavorite(DANGLING_URI)

        favorites.openFromGrid()

        // A typed, empty-but-successful lookup confirms this exact URI is
        // dangling. This differs from Unavailable, which retains the row.
        favorites.awaitEmpty(str(R.string.favorites_empty))
        favorites.awaitStoredCount(0, ::favoriteCount)
        assertEquals(0, favoriteCount())
    }

    // ------------------------------------------------------------------- delete

    @Test
    fun deniedDeleteKeepsTheSelectedItem() {
        grid.awaitItems(8)
        grid.openActions()
        actions.awaitOption("2 Favorite")
        selection.enterFromSingleItemActions()
        selection.awaitSelected(1)

        selection.requestDeleteWithPointer()
        respondToDeleteConsent(approved = false)

        selection.awaitMessage(str(R.string.delete_denied))
        selection.awaitSelected(1)

        selection.close()
        grid.awaitItems(8)
    }

    @Test
    fun approvedDeleteRemovesTheItemAndRefreshesTheGrid() {
        grid.awaitItems(8)
        // Subscribe before the request: the coordinators result flow is where
        // "approved" must be proved, not the fake source's change emission.
        val deleteResults = recordDeleteResults()
        val deleted = itemUri(0)
        grid.openActions()
        actions.awaitOption("2 Favorite")
        selection.enterFromSingleItemActions()
        selection.awaitSelected(1)

        selection.requestDeleteWithPointer()

        assertEquals(listOf(deleted), mediaDeleter.requests.last())
        assertEquals(listOf(deleted), deleteCoordinator.pendingUrisForTest())

        // The provider removes the row before the system returns RESULT_OK.
        mediaSource.remove(deleted)
        respondToDeleteConsent(approved = true)

        actions.awaitResult(deleteResults) {
            it is DeleteResult.Deleted && deleted in it.uris
        }
        val approved = deleteResults.filterIsInstance<DeleteResult.Deleted>()
        assertEquals(1, approved.size)
        assertEquals(listOf(deleted), approved.single().uris)
        assertTrue(
            "approval must never surface as Denied/Failed: $deleteResults",
            deleteResults.none { it is DeleteResult.Denied || it is DeleteResult.Failed },
        )
        assertNull(deleteCoordinator.pendingUrisForTest())

        grid.awaitItems(7)

        // Focus moved to the next item, which opens in the viewer.
        grid.openFocusedItem()
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")
    }

    // ---------------------------------------------------------- process death

    @Test
    fun aPushedViewerSurvivesRecreation() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        viewer.recreate()

        viewer.awaitItem("alpaca.jpg")
        viewer.close()
        grid.awaitItems(8)
    }

    @Test
    fun aRecreatedViewerRestoresTheCurrentItemNotTheOpenedItem() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")
        viewer.pageRight()
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")

        viewer.recreate()

        // The route's original screen still names alpaca; the saveable current
        // item must win so recreation lands on banana.
        viewer.awaitItem("banana.jpg")
        viewer.awaitItemGone("alpaca.jpg")
    }

    @Test
    fun aPushedActionsRouteSurvivesRecreation() {
        grid.awaitItems(8)
        grid.openActions()
        actions.awaitOption("2 Favorite")

        actions.recreate()

        actions.awaitOption("2 Favorite")
        actions.dismiss()
        grid.awaitItems(8)
    }

    @Test
    fun aPushedDetailsRouteSurvivesRecreation() {
        grid.awaitItems(8)
        grid.openActions()
        actions.awaitOption("2 Favorite")
        // Row 5 of a single image's menu is Details.
        actions.openDetailsFromGrid()
        // "Dimensions" is a Details row label; the viewer/grid never render it.
        details.awaitOpen()

        details.recreate()

        details.awaitOpen()
        details.close()
        grid.awaitItems(8)
    }

    // ---------------------------------------------------------------- key hold

    @Test
    fun aHeldOkOnALoadedViewerTogglesChromeOnce() {
        grid.awaitItems(8)
        // A settled press gets us onto the stationary, fully loaded viewer.
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        // One frame: DOWN(0), DOWN(1), UP(1). With the initial-press guard the
        // first OK hides the chrome (header + hint bar) and the repeat is
        // swallowed. Without the guard the second toggle shows it again.
        viewer.burstToggleChrome(repeats = 1)

        viewer.awaitItemGone("alpaca.jpg")
        viewer.awaitHintGone(str(R.string.viewer_hint_item))
    }

    @Test
    fun aHeldCallOnALoadedViewerStartsTheSlideshowOnce() {
        grid.awaitItems(8)
        grid.openFocusedItem()
        viewer.awaitItem("alpaca.jpg")

        // With the guard the initial Call starts the show and the repeat is
        // swallowed. Without it the second Call stops the show, and the
        // non-slideshow transport advertises Slideshow instead of Next.
        viewer.burstStartSlideshow(repeats = 1)

        viewer.awaitHint(str(R.string.viewer_hint_next))
        viewer.awaitStopHint(str(R.string.viewer_hint_stop))
        viewer.awaitHintGone(str(R.string.viewer_hint_slideshow))
    }

    @Test
    fun heldDirectionRepeatsThroughTheGrid() {
        grid.awaitItems(8)

        // One initial press plus one repeat is two Down moves from index 0 on a
        // three-column grid: alpaca -> dolphin -> giraffe. A guarded direction
        // would stop at dolphin; Right/Left wrap inside the row, so Down is the
        // honest probe of repeated navigation.
        grid.repeatDown(repeats = 1)
        grid.openFocusedItem()

        viewer.awaitItem("giraffe.jpg")
        viewer.awaitItemGone("alpaca.jpg")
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
    private val grid by lazy { GalleryGridRobot(composeRule, this) }
    private val favorites by lazy { FavoritesRobot(composeRule, this) }
    private val access by lazy { AccessRobot(composeRule, this) }

    @Test
    fun thePartialBannerAppearsAndOkRequestsMoreAccess() {
        // This text is rendered only while the app holds selected-only access.
        access.awaitPartialBanner(str(R.string.root_partial_banner))
        assertEquals(com.crowleysimon.gallery.data.AccessState.Partial, currentAccess())

        // Grid -> banner. The grid's "# Search" hint disappears once the banner
        // takes focus, confirming the move before OK.
        access.focusPartialBanner(str(R.string.title_search))
        access.assertPartialBannerFocused()
        access.requestMoreAccess()

        access.awaitFullAccessRequest()
    }

    @Test
    fun partialAccessKeepsADanglingFavoriteThatFullAccessWouldPrune() {
        access.awaitPartialBanner(str(R.string.root_partial_banner))
        val kept = itemUri(0)
        seedFavorite(kept, addedAtEpochSec = 1_792_490_400L)
        seedFavorite(DANGLING_URI, addedAtEpochSec = 1_792_486_800L)

        // Grid -> banner -> strip; then Photos -> Albums -> Favorites.
        favorites.openFromGrid(partialAccess = true)

        // The resolvable row is listed; the missing one stays in Room because
        // under partial access a missing URI may simply be unselected.
        favorites.awaitItems(1)
        assertEquals(2, favoriteCount())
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
    private val grid by lazy { GalleryGridRobot(composeRule, this) }
    private val access by lazy { AccessRobot(composeRule, this) }

    @Test
    fun deniedThenGrantedReachesTheGrid() {
        // The recovery copy, not the first-run onboarding copy.
        access.awaitDeniedTitle(str(R.string.permission_denied_title))
        assertEquals(com.crowleysimon.gallery.data.AccessState.Denied, currentAccess())

        grantFullAccess()

        grid.awaitItems(8)
        access.awaitDeniedTitleGone(str(R.string.permission_denied_title))
    }
}
