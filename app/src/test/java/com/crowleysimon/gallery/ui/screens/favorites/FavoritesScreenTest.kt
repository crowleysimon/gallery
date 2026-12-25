package com.crowleysimon.gallery.ui.screens.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.favorites.FavoritesArea
import com.crowleysimon.gallery.testing.robots.favorites.FavoritesHint
import com.crowleysimon.gallery.testing.robots.favorites.FavoritesInput
import com.crowleysimon.gallery.testing.robots.favorites.FavoritesRobot
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritesScreenTest {
    @get:Rule
    val favorites = FavoritesRobot()

    private val items = (0 until 6).map { galleryItem(it) }
    private var state by mutableStateOf(flatState(items))
    private val activated = mutableListOf<MediaItem>()
    private val called = mutableListOf<MediaItem>()
    private val actions = mutableListOf<MediaItem>()
    private var selectMoreCalls = 0
    private var exitCalls = 0
    private var searchCalls = 0
    private var emptyActionCalls = 0

    private fun flatState(
        items: List<MediaItem>,
        focusIndex: Int = 0,
        partialAccess: Boolean = false,
    ) = FavoritesUiState(
        groups = listOf(GalleryGroup(title = null, items = items)),
        total = items.size,
        loading = false,
        partialAccess = partialAccess,
        columns = 3,
        favoriteUris = items.map { it.uri }.toSet(),
        focusUri = items.getOrNull(focusIndex)?.uri,
    )

    private fun setScreen(
        initial: FavoritesUiState,
        entryFocus: RootEntryFocus = RootEntryFocus.Content,
        controller: AppController? = null,
    ) {
        state = initial
        favorites.showScreen(
            state = { state },
            entryFocus = entryFocus,
            callbacks = FavoritesCallbacks(
                onFocus = { uri -> state = state.copy(focusUri = uri) },
                onActivate = { activated += it },
                onCall = { called += it },
                onTabSelected = {},
                onSelectMore = { selectMoreCalls++ },
                onExit = { exitCalls++ },
                onActions = { actions += it },
                onSearch = { searchCalls++ },
                onEmptyActions = { emptyActionCalls++ },
            ),
            controller = controller,
        )
    }

    @Test
    fun theHeaderCountAndFavoriteStarsRender() {
        setScreen(flatState(items).copy(total = 42))

        favorites.assertHeaderDisplayed()
        favorites.assertItemCountDisplayed("42 items")
        favorites.assertFavoriteBadgeCount(items.size)
        favorites.assertMediaImageDisplayed(items[0].name)
    }

    @Test
    fun theGridStartsFocusedAndOkOpensTheFocusedItem() {
        setScreen(flatState(items))
        favorites.assertAreaFocused(FavoritesArea.Grid)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Confirm)
        favorites.runOnIdle { assertEquals(listOf(items[0]), activated) }
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        setScreen(flatState(items))

        favorites.press(FavoritesArea.Grid, FavoritesInput.Up)
        favorites.assertAreaFocused(FavoritesArea.Tabs)

        favorites.press(FavoritesArea.Tabs, FavoritesInput.Down)
        favorites.assertAreaFocused(FavoritesArea.Grid)
    }

    @Test
    fun thePartialBannerSitsBetweenTheTabsAndTheGrid() {
        setScreen(flatState(items, partialAccess = true))
        favorites.assertAreaFocused(FavoritesArea.Grid)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Up)
        favorites.assertAreaFocused(FavoritesArea.PartialBanner)

        favorites.press(FavoritesArea.PartialBanner, FavoritesInput.Confirm)
        favorites.runOnIdle { assertEquals(1, selectMoreCalls) }

        favorites.press(FavoritesArea.PartialBanner, FavoritesInput.Up)
        favorites.assertAreaFocused(FavoritesArea.Tabs)

        favorites.press(FavoritesArea.Tabs, FavoritesInput.Down)
        favorites.assertAreaFocused(FavoritesArea.Grid)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Up)
        favorites.press(FavoritesArea.PartialBanner, FavoritesInput.Down)
        favorites.assertAreaFocused(FavoritesArea.Grid)

        favorites.click(FavoritesArea.PartialBanner)
        favorites.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun aFocusedVideoOffersCallPlayAndCallOpensIt() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        setScreen(flatState(listOf(clip)))

        favorites.assertHintExists(FavoritesHint.Call)
        favorites.press(FavoritesArea.Grid, FavoritesInput.Call)
        favorites.runOnIdle { assertEquals(listOf(clip), called) }

        favorites.clickHint(FavoritesHint.Call)
        favorites.runOnIdle { assertEquals(listOf(clip, clip), called) }
    }

    @Test
    fun aFocusedPhotoOffersSlideshowOnCallAndActions() {
        setScreen(flatState(items))

        favorites.assertHintAbsent(FavoritesHint.Ok)
        favorites.assertHintExists(FavoritesHint.Call)
        favorites.assertSlideshowLabelExists()

        favorites.press(FavoritesArea.Grid, FavoritesInput.Actions)
        favorites.runOnIdle { assertEquals(listOf(items[0]), actions) }

        favorites.clickHint(FavoritesHint.Actions)
        favorites.runOnIdle { assertEquals(listOf(items[0], items[0]), actions) }
    }

    @Test
    fun hintsAreHonestForGridBannerAndTabs() {
        setScreen(flatState(items, partialAccess = true))

        favorites.assertHintExists(FavoritesHint.Call)
        favorites.assertHintExists(FavoritesHint.Actions)
        favorites.assertHintExists(FavoritesHint.Up)
        favorites.assertHintExists(FavoritesHint.Search)
        favorites.assertHintAbsent(FavoritesHint.Ok)
        favorites.assertHintAbsent(FavoritesHint.Back)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Up)
        favorites.assertHintExists(FavoritesHint.Up)
        favorites.assertHintAbsent(FavoritesHint.Ok)
        favorites.assertHintAbsent(FavoritesHint.Back)
        favorites.assertHintAbsent(FavoritesHint.Search)

        favorites.press(FavoritesArea.PartialBanner, FavoritesInput.Up)
        favorites.assertHintExists(FavoritesHint.Down)
        favorites.assertHintAbsent(FavoritesHint.Ok)
        favorites.assertHintAbsent(FavoritesHint.Back)
    }

    @Test
    fun hardwareStarOpensActionsAndCallPlaysVideoUnlessTabsOwnFocus() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        val controller = AppController(Navigator())
        setScreen(flatState(listOf(clip)), controller = controller)

        favorites.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Star))
            assertEquals(listOf(clip), actions)
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        assertEquals(listOf(clip), called)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Up)
        favorites.runOnIdle {
            assertFalse(controller.handleKey(HardwareKey.Star))
            assertFalse(controller.handleKey(HardwareKey.Call))
        }
    }

    @Test
    fun enteringFromATabSwitchStartsOnTheStrip() {
        setScreen(flatState(items), entryFocus = RootEntryFocus.Tabs)

        favorites.assertAreaFocused(FavoritesArea.Tabs)
        favorites.press(FavoritesArea.Tabs, FavoritesInput.Down)
        favorites.assertAreaFocused(FavoritesArea.Grid)
    }

    @Test
    fun clearingTheGridHandsFocusToTheEmptyState() {
        setScreen(flatState(items))
        favorites.assertAreaFocused(FavoritesArea.Grid)

        state = FavoritesUiState(loading = false, columns = 3)
        favorites.waitForIdle()

        favorites.assertAreaFocused(FavoritesArea.Empty)
        favorites.press(FavoritesArea.Empty, FavoritesInput.Up)
        favorites.assertAreaFocused(FavoritesArea.Tabs)
    }

    @Test
    fun anEmptyFavoritesGridOffersOnlyGlobalActions() {
        setScreen(FavoritesUiState(loading = false, columns = 3))

        favorites.assertAreaDisplayed(FavoritesArea.Empty)
        favorites.assertEmptyMessageDisplayed()
        favorites.assertHintAbsent(FavoritesHint.Ok)
        favorites.assertHintAbsent(FavoritesHint.Call)
        favorites.assertHintExists(FavoritesHint.Actions)
        favorites.assertHintExists(FavoritesHint.Search)

        favorites.press(FavoritesArea.Empty, FavoritesInput.Up)
        favorites.assertAreaFocused(FavoritesArea.Tabs)
    }

    @Test
    fun starOnAnEmptyGridOpensTheGlobalActionsMenu() {
        val controller = AppController(Navigator())
        setScreen(FavoritesUiState(loading = false, columns = 3), controller = controller)

        favorites.press(FavoritesArea.Empty, FavoritesInput.Actions)
        favorites.runOnIdle { assertEquals(1, emptyActionCalls) }

        favorites.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        favorites.runOnIdle { assertEquals(2, emptyActionCalls) }

        favorites.clickHint(FavoritesHint.Actions)
        favorites.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun loadingShowsPlaceholderTiles() {
        setScreen(FavoritesUiState(loading = true, columns = 3))

        favorites.assertAreaFocused(FavoritesArea.LoadingGrid)
        favorites.assertAreaAbsent(FavoritesArea.Empty)
    }

    @Test
    fun poundOpensSearchFromTheGridAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(flatState(items), controller = controller)

        favorites.press(FavoritesArea.Grid, FavoritesInput.Search)
        favorites.runOnIdle { assertEquals(1, searchCalls) }

        favorites.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        favorites.assertHintExists(FavoritesHint.Search)
        favorites.clickHint(FavoritesHint.Search)
        assertEquals(3, searchCalls)
        favorites.assertHintExists(FavoritesHint.Call)
    }
}
