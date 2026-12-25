package com.crowleysimon.gallery

import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.ExifSummary
import com.crowleysimon.gallery.testing.FakeExifReader
import com.crowleysimon.gallery.testing.FlowTestBase
import com.crowleysimon.gallery.testing.robots.activity.AlbumsRobot
import com.crowleysimon.gallery.testing.robots.activity.DetailsRobot
import com.crowleysimon.gallery.testing.robots.activity.FavoritesRobot
import com.crowleysimon.gallery.testing.robots.activity.GalleryGridRobot
import com.crowleysimon.gallery.testing.robots.activity.MediaActionsRobot
import com.crowleysimon.gallery.testing.robots.activity.SearchRobot
import com.crowleysimon.gallery.testing.robots.activity.SelectionRobot
import com.crowleysimon.gallery.testing.robots.activity.ViewerRobot
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Layer-4 end-to-end tests for:
 * - Albums tab navigation, album-scoped Viewer paging, album slideshow menu,
 *   album Actions (favorite) & Search.
 * - Multi-select mode on Photos (toggle items, Select all, Clear selection,
 *   Done, and batch Delete).
 * - Details screen EXIF metadata rendering and D-pad scrolling.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class AlbumsAndSelectionFlowTest : FlowTestBase() {
    private val grid by lazy { GalleryGridRobot(composeRule, this) }
    private val albums by lazy { AlbumsRobot(composeRule, this) }
    private val viewer by lazy { ViewerRobot(composeRule, this) }
    private val search by lazy { SearchRobot(composeRule, this) }
    private val favorites by lazy { FavoritesRobot(composeRule, this) }
    private val actions by lazy { MediaActionsRobot(composeRule, this) }
    private val selection by lazy { SelectionRobot(composeRule, this) }
    private val details by lazy { DetailsRobot(composeRule, this) }

    @Inject
    lateinit var exifReader: FakeExifReader

    // ------------------------------------------------------------------ albums

    @Test
    fun albumViewerIsScopedToThatAlbumAndBackReturnsThroughAlbumContents() {
        grid.awaitItems(8)
        albums.openFromGrid()

        // Default seed has 2 albums: Camera (6 items) and Screenshots (2 items).
        albums.awaitAlbumCount(2)
        albums.awaitAlbum("Camera")
        albums.awaitAlbum("Screenshots")

        // Move focus from TabStrip into Albums list, select Screenshots (row 1).
        albums.focusSecondAlbum()
        albums.openFocusedAlbum()

        // AlbumContentsScreen for Screenshots shows "2 items".
        albums.awaitItems(2)
        albums.awaitAlbum("Screenshots")

        // Open first item in Screenshots (giraffe.jpg), page Right to unicorn.jpg.
        albums.openFirstItem()
        viewer.awaitItem("giraffe.jpg")

        viewer.pageRight()
        viewer.awaitItem("unicorn.jpg")
        viewer.awaitItemGone("giraffe.jpg")

        // Right past the end of Screenshots stays on unicorn.jpg (does not leak
        // into Camera items like alpaca.jpg).
        viewer.pageRight()
        viewer.awaitItem("unicorn.jpg")
        viewer.awaitItemGone("alpaca.jpg")

        // Back -> Screenshots album -> Back -> Albums tab.
        viewer.close()
        albums.awaitItems(2)
        albums.close()
        albums.awaitAlbumCount(2)
    }

    @Test
    fun albumsStarMenuStartsSlideshowForSelectedAlbum() {
        grid.awaitItems(8)
        albums.openFromGrid()
        albums.awaitAlbumCount(2)

        // Enter list and move to Screenshots (row 1).
        albums.focusSecondAlbum()

        // `*` opens NumberedMenuDialog (a Dialog window) with Open / Slideshow.
        albums.openActions()
        actions.startSelectedAlbumSlideshowWithClick()

        // Viewer opens in slideshow mode; stopping with OK reveals giraffe.jpg.
        viewer.awaitHint(str(R.string.viewer_hint_next))
        viewer.stopSlideshowWithOk()
        viewer.awaitItem("giraffe.jpg")
        viewer.awaitHint(str(R.string.viewer_hint_slideshow))
    }

    @Test
    fun albumContentsActionsFavoritesItemAndHashOpensSearch() {
        grid.awaitItems(8)
        albums.openFromGrid()
        albums.awaitAlbumCount(2)

        // Open Screenshots album (row 1).
        albums.focusSecondAlbum()
        albums.openFocusedAlbum()
        albums.awaitItems(2)

        // `*` on album item opens Actions (no Select row since allowSelect = false).
        albums.openActions()
        actions.awaitOption("2 Favorite")
        actions.awaitOptionGone("6 Select")
        actions.favoriteFocusedItem()

        // Returns to Screenshots album and persists favorite for giraffe.jpg (index 6).
        albums.awaitItems(2)
        favorites.awaitStoredCount(1, ::favoriteCount)
        assertTrue(runBlocking { favoriteDao.contains(itemUri(6)) })

        // `#` from AlbumContents opens Search; Back returns to Screenshots album.
        albums.openSearch()
        search.awaitOpen()
        search.close()
        albums.awaitItems(2)
    }

    // --------------------------------------------------------------- selection

    @Test
    fun selectionModeMultiSelectSelectAllClearAndBatchDelete() {
        grid.awaitItems(8)
        val deleteResults = recordDeleteResults()

        // Enter selection on alpaca.jpg (`*` -> `6`).
        grid.openActions()
        actions.awaitOption("6 Select")
        selection.enterFromSingleItemActions()
        selection.awaitSelected(1)

        // Move Right to banana.jpg and toggle with OK -> 2 selected.
        selection.moveRight()
        selection.toggleFocusedItem()
        selection.awaitSelected(2)

        // `*` opens Selection MORE overlay: 1 Select all, 2 Clear selection, 3 Done.
        selection.openMoreActions()
        actions.awaitOption("1 Select all")
        selection.selectAll()
        selection.awaitSelected(8)

        // `*` -> `2` (Clear selection) clears all selected items ("0 selected").
        selection.openMoreActions()
        actions.awaitOption("2 Clear selection")
        selection.clearSelection()
        selection.awaitSelected(0)

        // `*` -> `3` (Done) exits selection mode back to the normal grid.
        selection.openMoreActions()
        actions.awaitOption("3 Done")
        selection.finish()
        grid.awaitItems(8)

        // Re-enter selection on banana.jpg (focused), add alpaca.jpg, batch delete both.
        grid.openActions()
        actions.awaitOption("6 Select")
        selection.enterFromSingleItemActions()
        selection.awaitSelected(1)

        selection.moveLeft()
        selection.toggleFocusedItem()
        selection.awaitSelected(2)

        val expectedDeleted = setOf(itemUri(0), itemUri(1))
        selection.requestDeleteWithKeyboard()

        assertEquals(expectedDeleted, mediaDeleter.requests.last().toSet())
        expectedDeleted.forEach { mediaSource.remove(it) }
        respondToDeleteConsent(approved = true)

        actions.awaitResult(deleteResults) {
            it is DeleteResult.Deleted && it.uris.toSet() == expectedDeleted
        }
        // Deleting every selected item exits selection mode and leaves 6 items.
        grid.awaitItems(6)
    }

    // ------------------------------------------------------------ details exif

    @Test
    fun detailsDisplaysExifMetadataAndScrollsWithDpad() {
        grid.awaitItems(8)
        exifReader.summary = ExifSummary(
            make = "Fujifilm",
            model = "X100VI",
            fNumber = "f/2.0",
            exposure = "1/500 s",
            iso = "160",
            focalLength = "23.0 mm",
        )

        grid.openActions()
        actions.awaitOption("5 Details")
        actions.openDetailsFromGrid()

        // Origin: Actions (never renders EXIF fields or "Dimensions").
        details.awaitOpen()
        details.awaitMetadata("Fujifilm")
        details.awaitMetadata("X100VI")
        details.awaitMetadata("f/2.0")
        details.awaitMetadata("1/500 s")
        details.awaitMetadata("160")
        details.awaitMetadata("23.0 mm")

        // D-pad Down/Up scrolls the details list cleanly, Back returns to grid.
        details.scrollDown()
        details.scrollUp()
        details.close()
        grid.awaitItems(8)
    }
}
