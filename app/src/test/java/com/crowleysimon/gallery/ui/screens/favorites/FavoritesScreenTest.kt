package com.crowleysimon.gallery.ui.screens.favorites

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.theme.GalleryTheme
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
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
        composeRule.setContent {
            CompositionLocalProvider(LocalRootEntryFocus provides entryFocus) {
                GalleryTheme {
                    FavoritesScreen(
                        state = state,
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
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun theHeaderCountAndFavoriteStarsRender() {
        setScreen(flatState(items).copy(total = 42))

        composeRule.onAllNodesWithText("Favorites").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("42 items", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag("favorite-badge", useUnmergedTree = true).assertCountEquals(items.size)
        composeRule.onNodeWithContentDescription(items[0].name).assertIsDisplayed()
    }

    @Test
    fun theGridStartsFocusedAndOkOpensTheFocusedItem() {
        setScreen(flatState(items))
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(listOf(items[0]), activated) }
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        setScreen(flatState(items))

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()
    }

    @Test
    fun thePartialBannerSitsBetweenTheTabsAndTheGrid() {
        setScreen(flatState(items, partialAccess = true))
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(1, selectMoreCalls) }

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performClick()
        composeRule.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun aFocusedVideoOffersCallPlayAndCallOpensIt() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        setScreen(flatState(listOf(clip)))

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.runOnIdle { assertEquals(listOf(clip), called) }

        composeRule.onNodeWithTag("hint-Call").performClick()
        composeRule.runOnIdle { assertEquals(listOf(clip, clip), called) }
    }

    @Test
    fun aFocusedPhotoOffersSlideshowOnCallAndActions() {
        setScreen(flatState(items))

        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithText("Slideshow").assertExists()

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(listOf(items[0]), actions) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(listOf(items[0], items[0]), actions) }
    }

    @Test
    fun hintsAreHonestForGridBannerAndTabs() {
        setScreen(flatState(items, partialAccess = true))

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-▲").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("hint-▲").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-#").assertDoesNotExist()

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("hint-▼").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }

    @Test
    fun hardwareStarOpensActionsAndCallPlaysVideoUnlessTabsOwnFocus() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        val controller = AppController(Navigator())
        setScreen(flatState(listOf(clip)), controller = controller)

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Star))
            assertEquals(listOf(clip), actions)
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        assertEquals(listOf(clip), called)

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.runOnIdle {
            assertFalse(controller.handleKey(HardwareKey.Star))
            assertFalse(controller.handleKey(HardwareKey.Call))
        }
    }

    @Test
    fun enteringFromATabSwitchStartsOnTheStrip() {
        setScreen(flatState(items), entryFocus = RootEntryFocus.Tabs)

        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()
    }

    @Test
    fun clearingTheGridHandsFocusToTheEmptyState() {
        setScreen(flatState(items))
        composeRule.onNodeWithTag("favorites-grid").assertIsFocused()

        state = FavoritesUiState(loading = false, columns = 3)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("favorites-empty").assertIsFocused()
        composeRule.onNodeWithTag("favorites-empty").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
    }

    @Test
    fun anEmptyFavoritesGridOffersOnlyGlobalActions() {
        setScreen(FavoritesUiState(loading = false, columns = 3))

        composeRule.onNodeWithTag("favorites-empty").assertIsDisplayed()
        composeRule.onNodeWithText("No favorites to show").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()

        composeRule.onNodeWithTag("favorites-empty").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
    }

    @Test
    fun starOnAnEmptyGridOpensTheGlobalActionsMenu() {
        val controller = AppController(Navigator())
        setScreen(FavoritesUiState(loading = false, columns = 3), controller = controller)

        composeRule.onNodeWithTag("favorites-empty").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(1, emptyActionCalls) }

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        composeRule.runOnIdle { assertEquals(2, emptyActionCalls) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun loadingShowsPlaceholderTiles() {
        setScreen(FavoritesUiState(loading = true, columns = 3))

        composeRule.onNodeWithTag("favorites-grid-loading").assertIsFocused()
        composeRule.onNodeWithTag("favorites-empty").assertDoesNotExist()
    }

    @Test
    fun poundOpensSearchFromTheGridAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(flatState(items), controller = controller)

        composeRule.onNodeWithTag("favorites-grid").performKeyInput { pressKey(Key.Pound) }
        composeRule.runOnIdle { assertEquals(1, searchCalls) }

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-#").performClick()
        assertEquals(3, searchCalls)
        composeRule.onNodeWithTag("hint-Call").assertExists()
    }
}
