package com.crowleysimon.gallery

import android.view.KeyEvent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.ExifSummary
import com.crowleysimon.gallery.testing.FakeExifReader
import com.crowleysimon.gallery.testing.FlowTestBase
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

    @Inject
    lateinit var exifReader: FakeExifReader

    // ------------------------------------------------------------------ albums

    @Test
    fun albumViewerIsScopedToThatAlbumAndBackReturnsThroughAlbumContents() {
        awaitCount(8)
        openAlbumsTab()

        // Default seed has 2 albums: Camera (6 items) and Screenshots (2 items).
        awaitContains("2 albums")
        awaitText("Camera")
        awaitText("Screenshots")

        // Move focus from TabStrip into Albums list, select Screenshots (row 1).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)

        // AlbumContentsScreen for Screenshots shows "2 items".
        awaitCount(2)
        awaitText("Screenshots")

        // Open first item in Screenshots (giraffe.jpg), page Right to unicorn.jpg.
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("giraffe.jpg")

        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("unicorn.jpg")
        awaitNoText("giraffe.jpg")

        // Right past the end of Screenshots stays on unicorn.jpg (does not leak
        // into Camera items like alpaca.jpg).
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        awaitText("unicorn.jpg")
        awaitNoText("alpaca.jpg")

        // Back -> Screenshots album -> Back -> Albums tab.
        pressBack()
        awaitCount(2)
        pressBack()
        awaitContains("2 albums")
    }

    @Test
    fun albumsStarMenuStartsSlideshowForSelectedAlbum() {
        awaitCount(8)
        openAlbumsTab()
        awaitContains("2 albums")

        // Enter list and move to Screenshots (row 1).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_DOWN)

        // `*` opens NumberedMenuDialog (a Dialog window) with Open / Slideshow.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Slideshow")
        composeRule.onNodeWithText("2 Slideshow").performClick()
        composeRule.waitForIdle()

        // Viewer opens in slideshow mode; stopping with OK reveals giraffe.jpg.
        awaitText(str(R.string.viewer_hint_next))
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitText("giraffe.jpg")
        awaitText(str(R.string.viewer_hint_slideshow))
    }

    @Test
    fun albumContentsActionsFavoritesItemAndHashOpensSearch() {
        awaitCount(8)
        openAlbumsTab()
        awaitContains("2 albums")

        // Open Screenshots album (row 1).
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitCount(2)

        // `*` on album item opens Actions (no Select row since allowSelect = false).
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Favorite")
        awaitNoText("6 Select")
        key(KeyEvent.KEYCODE_2)

        // Returns to Screenshots album and persists favorite for giraffe.jpg (index 6).
        awaitCount(2)
        composeRule.waitUntil(5_000) { favoriteCount() == 1 }
        assertTrue(runBlocking { favoriteDao.contains(itemUri(6)) })

        // `#` from AlbumContents opens Search; Back returns to Screenshots album.
        key(KeyEvent.KEYCODE_POUND)
        awaitText("Query")
        pressBack()
        awaitCount(2)
    }

    // --------------------------------------------------------------- selection

    @Test
    fun selectionModeMultiSelectSelectAllClearAndBatchDelete() {
        awaitCount(8)
        val deleteResults = recordDeleteResults()

        // Enter selection on alpaca.jpg (`*` -> `6`).
        key(KeyEvent.KEYCODE_STAR)
        awaitText("6 Select")
        key(KeyEvent.KEYCODE_6)
        awaitContains("1 selected")

        // Move Right to banana.jpg and toggle with OK -> 2 selected.
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitContains("2 selected")

        // `*` opens Selection MORE overlay: 1 Select all, 2 Clear selection, 3 Done.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("1 Select all")
        key(KeyEvent.KEYCODE_1)
        awaitContains("8 selected")

        // `*` -> `2` (Clear selection) clears all selected items ("0 selected").
        key(KeyEvent.KEYCODE_STAR)
        awaitText("2 Clear selection")
        key(KeyEvent.KEYCODE_2)
        awaitContains("0 selected")

        // `*` -> `3` (Done) exits selection mode back to the normal grid.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("3 Done")
        key(KeyEvent.KEYCODE_3)
        awaitCount(8)

        // Re-enter selection on banana.jpg (focused), add alpaca.jpg, batch delete both.
        key(KeyEvent.KEYCODE_STAR)
        awaitText("6 Select")
        key(KeyEvent.KEYCODE_6)
        awaitContains("1 selected")

        key(KeyEvent.KEYCODE_DPAD_LEFT)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitContains("2 selected")

        val expectedDeleted = setOf(itemUri(0), itemUri(1))
        key(KeyEvent.KEYCODE_CALL)
        awaitText("2 Delete")
        key(KeyEvent.KEYCODE_2)
        awaitDeleteConsentLaunched()

        assertEquals(expectedDeleted, mediaDeleter.requests.last().toSet())
        expectedDeleted.forEach { mediaSource.remove(it) }
        respondToDeleteConsent(approved = true)

        composeRule.waitUntil(5_000) {
            deleteResults.any { it is DeleteResult.Deleted && it.uris.toSet() == expectedDeleted }
        }
        // Deleting every selected item exits selection mode and leaves 6 items.
        awaitCount(6)
    }

    // ------------------------------------------------------------ details exif

    @Test
    fun detailsDisplaysExifMetadataAndScrollsWithDpad() {
        awaitCount(8)
        exifReader.summary = ExifSummary(
            make = "Fujifilm",
            model = "X100VI",
            fNumber = "f/2.0",
            exposure = "1/500 s",
            iso = "160",
            focalLength = "23.0 mm",
        )

        key(KeyEvent.KEYCODE_STAR)
        awaitText("5 Details")
        key(KeyEvent.KEYCODE_5)

        // Origin: Actions (never renders EXIF fields or "Dimensions").
        awaitText("Dimensions")
        awaitText("Fujifilm")
        awaitText("X100VI")
        awaitText("f/2.0")
        awaitText("1/500 s")
        awaitText("160")
        awaitText("23.0 mm")

        // D-pad Down/Up scrolls the details list cleanly, Back returns to grid.
        key(KeyEvent.KEYCODE_DPAD_DOWN)
        key(KeyEvent.KEYCODE_DPAD_UP)
        pressBack()
        awaitCount(8)
    }

    // ----------------------------------------------------------------- helpers

    private fun openAlbumsTab() {
        key(KeyEvent.KEYCODE_DPAD_UP)
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
    }
}
