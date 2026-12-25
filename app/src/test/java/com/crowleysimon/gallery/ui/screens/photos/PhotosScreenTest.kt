package com.crowleysimon.gallery.ui.screens.photos

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.domain.DateGroupLabel
import com.crowleysimon.gallery.domain.DateGroups
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import com.crowleysimon.gallery.testing.robots.photos.PhotosScreenRobot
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
    val composeRule = ScreenTestHarness()
    private val screen = PhotosScreenRobot(composeRule)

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
        screen.setContent {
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
        screen.waitForIdle()
    }

    @Test
    fun tilesRenderNameDerivedContentDescriptions() {
        val items = listOf(
            galleryItem(0, name = "Beach.jpg"),
            galleryItem(1, name = "Sunset.jpg"),
        )
        setScreen(flatState(items))

        screen.assertPhotoDisplayed("Beach.jpg")
        screen.assertPhotoDisplayed("Sunset.jpg")
    }

    @Test
    fun theHeaderShowsTheLibraryCount() {
        val items = (0 until 5).map { galleryItem(it) }
        setScreen(flatState(items).copy(total = 450))

        screen.assertLibraryCountDisplayed(450)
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

        screen.assertDateGroupDisplayed("Today")
        screen.assertDateGroupDisplayed("September")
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
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionRight)
        assertEquals(items[1].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionRight)
        assertEquals(items[0].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionLeft)
        assertEquals(items[1].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionDown)
        assertEquals(items[3].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionLeft)
        assertEquals(items[2].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionUp)
        assertEquals(items[0].uri, state.focusUri)
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionDown)
        assertEquals(items[2].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionLeft)
        assertEquals(items[4].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionUp)
        assertEquals(items[1].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionDown)
        screen.pressGridKey(Key.DirectionRight)
        screen.pressGridKey(Key.DirectionDown)
        assertEquals(items[5].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionDown)
        assertEquals(items[0].uri, state.focusUri)

        screen.pressGridKey(Key.DirectionUp)
        screen.assertTabsFocused()
    }

    @Test
    fun dpadMovementScrollsAFarFocusedTileIntoView() {
        val items = (0 until 150).map { galleryItem(it) }
        setScreen(flatState(items))
        screen.assertGridFocused()

        repeat(30) {
            screen.pressGridKey(Key.DirectionDown)
        }

        assertEquals(items[90].uri, state.focusUri)
        screen.assertPhotoDisplayed(items[90].name)
    }

    @Test
    fun dpadDownFromTheLastItemWrapsToTheFirst() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = items.lastIndex))

        screen.pressGridKey(Key.DirectionDown)

        assertEquals(items.first().uri, state.focusUri)
        screen.assertPhotoDisplayed(items.first().name)
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items))
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertGridFocused()
    }

    @Test
    fun upFromTheFirstRowReachesTheBannerThenTheTabsAndDownReturns() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionUp)
        screen.assertPartialBannerFocused()

        screen.pressPartialBannerKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertGridFocused()

        screen.pressGridKey(Key.DirectionUp)
        screen.assertPartialBannerFocused()

        screen.pressPartialBannerKey(Key.DirectionDown)
        screen.assertGridFocused()
    }

    @Test
    fun enteringFromATabSwitchStartsOnTheStripAndDownReachesTheGrid() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items), entryFocus = RootEntryFocus.Tabs)

        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertGridFocused()
    }

    @Test
    fun okOnTheBannerAndTappingItBothSelectMore() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))

        screen.pressGridKey(Key.DirectionUp)
        screen.pressPartialBannerKey(Key.DirectionCenter)
        screen.runOnIdle { assertEquals(1, selectMoreCalls) }

        screen.clickPartialBanner()
        screen.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun hintsAreHonestForGridBannerAndTabFocus() {
        val items = (0 until 9).map { galleryItem(it) }
        setScreen(flatState(items, partialAccess = true))

        screen.assertHintExists("▲")
        screen.assertHintExists("Call")
        screen.assertHintExists("*")
        screen.assertHintExists("#")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")

        screen.pressGridKey(Key.DirectionUp)
        screen.assertHintExists("▲")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")
        screen.assertHintAbsent("#")

        screen.pressPartialBannerKey(Key.DirectionUp)
        screen.assertHintExists("▼")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")
    }

    @Test
    fun loadingShowsTwelvePlaceholderTiles() {
        setScreen(PhotosUiState(loading = true, groups = emptyList(), total = 0, columns = 3))

        screen.assertPlaceholderCount(12)
        screen.assertEmptyStateAbsent()
    }

    @Test
    fun loadingStateIsAFocusTargetForTabsAndBanner() {
        setScreen(PhotosUiState(loading = true, groups = emptyList(), total = 0, columns = 3))
        screen.assertLoadingGridFocused()

        screen.pressLoadingGridKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertLoadingGridFocused()

        screen.pressLoadingGridKey(Key.DirectionUp)
        screen.assertTabsFocused()

        // The "▼ Grid" hint has the same requester as TabStrip Down.
        screen.clickHint("▼")
        screen.assertLoadingGridFocused()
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
        screen.assertLoadingGridFocused()

        screen.pressLoadingGridKey(Key.DirectionUp)
        screen.assertPartialBannerFocused()

        screen.pressPartialBannerKey(Key.DirectionDown)
        screen.assertLoadingGridFocused()
    }

    @Test
    fun anEmptyLibraryShowsAShortMessage() {
        setScreen(PhotosUiState(loading = false, groups = emptyList(), total = 0, columns = 3))

        screen.assertEmptyStateDisplayed()
        screen.assertTextDisplayed("No media matches this view")
        screen.assertGridAbsent()
        screen.assertHintExists("#")
        screen.assertHintExists("*")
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

        screen.pressEmptyStateKey(Key.Multiply)
        screen.runOnIdle { assertEquals(1, emptyActionCalls) }

        screen.runOnIdle {
            assertTrue(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star),
            )
        }
        screen.runOnIdle { assertEquals(2, emptyActionCalls) }

        screen.clickHint("*")
        screen.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun favoritedTilesShowAStarBadge() {
        val items = listOf(galleryItem(0, name = "Loved.jpg"), galleryItem(1))
        setScreen(
            flatState(items).copy(favoriteUris = setOf(items.first().uri)),
        )

        screen.assertFavoriteBadgeCount(1)
    }

    @Test
    fun videoTilesShowADurationBadge() {
        val items = listOf(
            galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000),
        )
        setScreen(flatState(items))

        screen.assertTextDisplayed("1:05")
    }

    @Test
    fun tappingATileReportsFocusAndActivation() {
        val items = listOf(galleryItem(0, name = "Tap.jpg"))
        setScreen(flatState(items, focusIndex = -1).copy(focusUri = items.first().uri))

        screen.clickPhoto("Tap.jpg")
        screen.runOnIdle {
            assertEquals(items.first().uri, state.focusUri)
            assertTrue(activated.contains(items.first()))
        }
    }

    @Test
    fun scrollingNearTheEndAsksForMore() {
        val items = (0 until 150).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = items.lastIndex - 2))

        screen.runOnIdle { assertTrue(loadMoreCalls > 0) }
    }

    @Test
    fun aFocusedVideoOffersCallPlay() {
        val items = listOf(
            galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000),
        )
        setScreen(flatState(items))

        screen.assertHintAbsent("OK")
        screen.assertHintExists("Call")

        screen.pressGridKey(Key.Call)
        screen.runOnIdle { assertEquals(listOf(items[0]), called) }

        screen.clickHint("Call")
        screen.runOnIdle { assertEquals(listOf(items[0], items[0]), called) }
    }

    @Test
    fun aFocusedPhotoOffersSlideshowOnCallAndOkOpensIt() {
        val items = listOf(galleryItem(0, name = "Beach.jpg"))
        setScreen(flatState(items))

        screen.assertHintAbsent("OK")
        screen.assertHintExists("Call")
        screen.assertTextExists("Slideshow")

        screen.pressGridKey(Key.DirectionCenter)
        screen.runOnIdle {
            assertEquals(listOf(items[0]), activated)
            assertTrue(called.isEmpty())
        }
    }

    @Test
    fun anEmptyGridOffersNeitherOpenNorPlay() {
        setScreen(PhotosUiState(loading = false, groups = emptyList(), total = 0, columns = 3))

        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Call")
    }

    @Test
    fun starOpensActionsForTheFocusedItem() {
        val items = (0 until 3).map { galleryItem(it) }
        setScreen(flatState(items, focusIndex = 1))

        screen.assertHintExists("*")
        screen.pressGridKey(Key.Multiply)
        screen.runOnIdle { assertEquals(listOf(items[1]), actions) }

        screen.clickHint("*")
        screen.runOnIdle { assertEquals(listOf(items[1], items[1]), actions) }
    }

    @Test
    fun hardwareStarOpensActionsAndPoundOpensSearch() {
        val items = (0 until 3).map { galleryItem(it) }
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(flatState(items), controller = controller)

        screen.runOnIdle {
            assertTrue(
                controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Star),
            )
        }
        assertEquals(listOf(items[0]), actions)

        screen.runOnIdle {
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

        screen.pressGridKey(Key.Pound)
        screen.runOnIdle { assertEquals(1, searchCalls) }

        screen.runOnIdle {
            assertTrue(controller.handleKey(com.crowleysimon.gallery.ui.nav.HardwareKey.Pound))
        }
        assertEquals(2, searchCalls)

        screen.assertHintExists("#")
        screen.clickHint("#")
        assertEquals(3, searchCalls)
        screen.assertHintExists("Call")
        screen.assertTextExists("Slideshow")
    }

    @Test
    fun hardwareShortcutsDoNotActBehindTheTabStrip() {
        val items = (0 until 3).map { galleryItem(it) }
        val controller = com.crowleysimon.gallery.ui.nav.AppController(
            com.crowleysimon.gallery.ui.nav.Navigator(),
        )
        setScreen(flatState(items), controller = controller)
        screen.pressGridKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.runOnIdle {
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
