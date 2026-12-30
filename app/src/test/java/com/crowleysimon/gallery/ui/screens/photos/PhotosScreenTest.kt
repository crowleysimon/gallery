package com.crowleysimon.gallery.ui.screens.photos

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.DateGroupLabel
import com.crowleysimon.gallery.domain.DateGroups
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
class PhotosScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    private var state by mutableStateOf(PhotosUiState())
    private var selectMoreCalls = 0
    private var exitCalls = 0
    private var activated = mutableListOf<MediaItem>()
    private var called = mutableListOf<MediaItem>()
    private var actions = mutableListOf<MediaItem>()
    private var toggled = mutableListOf<String>()
    private var selectAllCalls = 0
    private var clearCalls = 0
    private var doneCalls = 0
    private val shared = mutableListOf<List<String>>()
    private val deleted = mutableListOf<List<String>>()
    private var loadMoreCalls = 0
    private var searchCalls = 0
    private var emptyActionCalls = 0

    private fun flatState(
        items: List<MediaItem>,
        focusIndex: Int = 0,
        partialAccess: Boolean = false,
    ) = PhotosUiState(
        groups = listOf(GalleryGroup(title = null, items = items)),
        total = items.size,
        loading = false,
        loadingMore = false,
        focusUri = items.getOrNull(focusIndex)?.uri,
        partialAccess = partialAccess,
        columns = 3,
    )

    private fun setScreen(
        initial: PhotosUiState,
        entryFocus: RootEntryFocus = RootEntryFocus.Content,
        controller: com.crowleysimon.gallery.ui.nav.AppController? = null,
    ) {
        state = initial
        composeRule.setContent {
            CompositionLocalProvider(LocalRootEntryFocus provides entryFocus) {
                GalleryTheme {
                    PhotosScreen(
                        state = state,
                        callbacks = PhotosCallbacks(
                            onFocus = { uri -> state = state.copy(focusUri = uri) },
                            onActivate = { activated += it },
                            onCall = { called += it },
                            onTabSelected = {},
                            onSelectMore = { selectMoreCalls++ },
                            onExit = { exitCalls++ },
                            onActions = { actions += it },
                            onToggleSelection = { uri ->
                                toggled += uri
                                state = state.copy(
                                    selectedUris = if (uri in state.selectedUris) {
                                        state.selectedUris - uri
                                    } else {
                                        state.selectedUris + uri
                                    },
                                )
                            },
                            onSelectAll = {
                                selectAllCalls++
                                state = state.copy(
                                    selectedUris = state.groups.flatMap { it.items }
                                        .map { it.uri },
                                )
                            },
                            onClearSelection = {
                                clearCalls++
                                state = state.copy(selectedUris = emptyList())
                            },
                            onDoneSelection = {
                                doneCalls++
                                state = state.copy(
                                    selectionMode = false,
                                    selectedUris = emptyList(),
                                )
                            },
                            onShare = { shared += it },
                            onDelete = { deleted += it },
                            onLoadMore = { loadMoreCalls++ },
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
    fun tilesRenderNameDerivedContentDescriptions() {
        val items = listOf(
            galleryItem(0, name = "Beach.jpg"),
            galleryItem(1, name = "Sunset.jpg"),
        )
        setScreen(flatState(items))

        composeRule.onNodeWithContentDescription("Beach.jpg").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sunset.jpg").assertIsDisplayed()
    }

    @Test
    fun theHeaderShowsTheLibraryCount() {
        val items = (0 until 5).map { galleryItem(it) }
        setScreen(flatState(items).copy(total = 450))

        composeRule.onNodeWithText("450 items", substring = true).assertIsDisplayed()
    }

    @Test
    fun dateGroupsRenderSpanningHeaders() {
        val items = listOf(
            galleryItem(0),
            galleryItem(5, timelineAtEpochSec = 1_789_898_400L),
        )
        setScreen(
            PhotosUiState(
                groups = DateGroups.group(items, SortOrder.NEWEST, clock),
                total = items.size,
                loading = false,
                columns = 3,
                focusUri = items.first().uri,
            ),
        )

        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("September").assertIsDisplayed()
    }

    @Test
    fun dpadMovementFollowsVisualRowsAcrossDateGroups() {
        val items = (0 until 6).map { galleryItem(it) }
        setScreen(
            PhotosUiState(
                groups = listOf(
                    GalleryGroup(title = DateGroupLabel.Today, items = items.subList(0, 2)),
                    GalleryGroup(title = DateGroupLabel.Yesterday, items = items.subList(2, 6)),
                ),
                total = items.size,
                loading = false,
                columns = 3,
                focusUri = items[0].uri,
            ),
        )
        val grid = composeRule.onNodeWithTag("photo-grid")
        grid.assertIsFocused()

        grid.performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(items[1].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(items[0].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(items[1].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(items[3].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(items[2].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(items[0].uri, state.focusUri)
        grid.assertIsFocused()

        grid.performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(items[2].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(items[4].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(items[1].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionDown) }
        grid.performKeyInput { pressKey(Key.DirectionRight) }
        grid.performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(items[5].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionDown) }
        assertEquals(items[0].uri, state.focusUri)

        grid.performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
    }

    @Test
    fun dpadMovementScrollsAFarFocusedTileIntoView() {
        val items = (0 until 150).map { galleryItem(it) }
        setScreen(flatState(items))
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        repeat(30) {
            composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionDown) }
        }

        assertEquals(items[90].uri, state.focusUri)
        composeRule.onNodeWithContentDescription(items[90].name).assertIsDisplayed()
    }

    @Test
    fun dpadDownFromTheLastItemWrapsToTheFirst() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = items.lastIndex))

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionDown) }

        assertEquals(items.first().uri, state.focusUri)
        composeRule.onNodeWithContentDescription(items.first().name).assertIsDisplayed()
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items))
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()
    }

    @Test
    fun upFromTheFirstRowReachesTheBannerThenTheTabsAndDownReturns() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()
    }

    @Test
    fun enteringFromATabSwitchStartsOnTheStripAndDownReachesTheGrid() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items), entryFocus = RootEntryFocus.Tabs)

        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("photo-grid").assertIsFocused()
    }

    @Test
    fun okOnTheBannerAndTappingItBothSelectMore() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(1, selectMoreCalls) }

        composeRule.onNodeWithTag("partial-banner").performClick()
        composeRule.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun hintsAreHonestForGridBannerAndTabFocus() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-▲").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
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
    fun loadingShowsTwelvePlaceholderTiles() {
        setScreen(PhotosUiState(loading = true, groups = emptyList(), total = 0, columns = 3))

        composeRule.onAllNodesWithTag("placeholder-tile").assertCountEquals(12)
        composeRule.onNodeWithTag("photos-empty").assertDoesNotExist()
    }

    @Test
    fun loadingStateIsAFocusTargetForTabsAndBanner() {
        setScreen(PhotosUiState(loading = true, groups = emptyList(), total = 0, columns = 3))
        composeRule.onNodeWithTag("photo-grid-loading").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid-loading").performKeyInput {
            pressKey(Key.DirectionUp)
        }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.onNodeWithTag("photo-grid-loading").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid-loading").performKeyInput {
            pressKey(Key.DirectionUp)
        }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        // The "▼ Grid" hint has the same requester as TabStrip Down.
        composeRule.onNodeWithTag("hint-▼").performClick()
        composeRule.onNodeWithTag("photo-grid-loading").assertIsFocused()
    }

    @Test
    fun loadingStateBannerDownReturnsToTheGrid() {
        setScreen(
            PhotosUiState(
                loading = true,
                groups = emptyList(),
                total = 0,
                columns = 3,
                partialAccess = true,
            ),
        )
        composeRule.onNodeWithTag("photo-grid-loading").assertIsFocused()

        composeRule.onNodeWithTag("photo-grid-loading").performKeyInput {
            pressKey(Key.DirectionUp)
        }
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performKeyInput {
            pressKey(Key.DirectionDown)
        }
        composeRule.onNodeWithTag("photo-grid-loading").assertIsFocused()
    }

    @Test
    fun anEmptyLibraryShowsAShortMessage() {
        setScreen(PhotosUiState(loading = false, groups = emptyList(), total = 0, columns = 3))

        composeRule.onNodeWithTag("photos-empty").assertIsDisplayed()
        composeRule.onNodeWithText("No media matches this view").assertIsDisplayed()
        composeRule.onNodeWithTag("photo-grid").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
    }

    @Test
    fun anEmptyGridOpensTheGlobalActionsMenuFromStarAndItsHint() {
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(
            PhotosUiState(loading = false, groups = emptyList(), total = 0, columns = 3),
            controller = controller,
        )

        composeRule.onNodeWithTag("photos-empty").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(1, emptyActionCalls) }

        composeRule.runOnIdle {
            assertTrue(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star),
            )
        }
        composeRule.runOnIdle { assertEquals(2, emptyActionCalls) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun favoritedTilesShowAStarBadge() {
        val items = listOf(galleryItem(0, name = "Loved.jpg"), galleryItem(1))
        setScreen(
            flatState(items).copy(favoriteUris = setOf(items.first().uri)),
        )

        composeRule.onAllNodesWithTag("favorite-badge", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun videoTilesShowADurationBadge() {
        val items = listOf(
            galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000),
        )
        setScreen(flatState(items))

        composeRule.onNodeWithText("1:05").assertIsDisplayed()
    }

    @Test
    fun tappingATileReportsFocusAndActivation() {
        val items = listOf(galleryItem(0, name = "Tap.jpg"))
        setScreen(flatState(items, focusIndex = -1).copy(focusUri = items.first().uri))

        composeRule.onNodeWithContentDescription("Tap.jpg").performClick()
        composeRule.runOnIdle {
            assertEquals(items.first().uri, state.focusUri)
            assertTrue(activated.contains(items.first()))
        }
    }

    @Test
    fun scrollingNearTheEndAsksForMore() {
        val items = (0 until 150).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = items.lastIndex - 2))

        composeRule.runOnIdle { assertTrue(loadMoreCalls > 0) }
    }

    @Test
    fun aFocusedVideoOffersCallPlay() {
        val items = listOf(
            galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000),
        )
        setScreen(flatState(items))

        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertExists()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.runOnIdle { assertEquals(listOf(items[0]), called) }

        composeRule.onNodeWithTag("hint-Call").performClick()
        composeRule.runOnIdle { assertEquals(listOf(items[0], items[0]), called) }
    }

    @Test
    fun aFocusedPhotoOffersSlideshowOnCallAndOkOpensIt() {
        val items = listOf(galleryItem(0, name = "Beach.jpg"))
        setScreen(flatState(items))

        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithText("Slideshow").assertExists()

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle {
            assertEquals(listOf(items[0]), activated)
            assertTrue(called.isEmpty())
        }
    }

    @Test
    fun anEmptyGridOffersNeitherOpenNorPlay() {
        setScreen(PhotosUiState(loading = false, groups = emptyList(), total = 0, columns = 3))

        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
    }

    @Test
    fun starOpensActionsForTheFocusedItem() {
        val items = (0 until 3).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = 1))

        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(listOf(items[1]), actions) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(listOf(items[1], items[1]), actions) }
    }

    @Test
    fun hardwareStarOpensActionsAndPoundOpensSearch() {
        val items = (0 until 3).map { galleryItem(it) }
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(flatState(items), controller = controller)

        composeRule.runOnIdle {
            assertTrue(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star),
            )
        }
        assertEquals(listOf(items[0]), actions)

        composeRule.runOnIdle {
            assertTrue(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Pound),
            )
        }
        assertEquals(1, searchCalls)
    }

    @Test
    fun poundOpensSearchFromTheGridAndTheHintIsTappable() {
        val items = listOf(galleryItem(0))
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(flatState(items), controller = controller)

        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.Pound) }
        composeRule.runOnIdle { assertEquals(1, searchCalls) }

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Pound))
        }
        assertEquals(2, searchCalls)

        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-#").performClick()
        assertEquals(3, searchCalls)
        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithText("Slideshow").assertExists()
    }

    @Test
    fun hardwareShortcutsDoNotActBehindTheTabStrip() {
        val items = (0 until 3).map { galleryItem(it) }
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(flatState(items), controller = controller)
        composeRule.onNodeWithTag("photo-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.runOnIdle {
            assertFalse(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star),
            )
            assertFalse(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Call),
            )
            assertFalse(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Pound),
            )
        }
        assertTrue(actions.isEmpty())
        assertTrue(called.isEmpty())
        assertEquals(0, searchCalls)
    }
}
