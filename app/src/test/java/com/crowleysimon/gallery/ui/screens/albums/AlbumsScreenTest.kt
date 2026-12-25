package com.crowleysimon.gallery.ui.screens.albums

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.photos.AlbumsScreenRobot
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import androidx.compose.runtime.CompositionLocalProvider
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
class AlbumsScreenTest {
    @get:Rule
    val composeRule = ComponentActivityHarness()
    private val screen = AlbumsScreenRobot(composeRule)

    private val buckets = listOf(
        Bucket("camera", "Camera", 12, galleryItem(0).uri, 900),
        Bucket("trips", "Trips", 4, galleryItem(1).uri, 800),
        Bucket("screens", "Screenshots", 21, galleryItem(2).uri, 700),
    )
    private var state by mutableStateOf(AlbumsUiState(buckets = buckets, loading = false))
    private val opened = mutableListOf<String>()
    private val slideshows = mutableListOf<String>()
    private val tabs = mutableListOf<RootTab>()
    private var selectMoreCalls = 0
    private var exitCalls = 0
    private var searchCalls = 0
    private var emptyActionCalls = 0

    private fun setScreen(
        initial: AlbumsUiState = AlbumsUiState(buckets = buckets, loading = false),
        entryFocus: RootEntryFocus = RootEntryFocus.Content,
        controller: AppController? = null,
    ) {
        state = initial
        screen.setContent {
            CompositionLocalProvider(LocalRootEntryFocus provides entryFocus) {
                GalleryTheme {
                    AlbumsScreen(
                        state = state,
                        callbacks = AlbumsCallbacks(
                            onOpenAlbum = { opened += it.id },
                            onSlideshow = { slideshows += it.id },
                            onTabSelected = { tabs += it },
                            onSelectMore = { selectMoreCalls++ },
                            onExit = { exitCalls++ },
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
    fun theHeaderRowsAndCoverImagesRender() {
        setScreen()

        screen.assertAlbumsHeaderDisplayed()
        screen.assertAlbumCountDisplayed(3)
        screen.assertAlbumRowDisplayed("Camera", 12)
    }

    @Test
    fun okOpensTheSelectedBucketAndDownMovesTheSelection() {
        setScreen()
        screen.assertListFocused()

        screen.pressListKey(Key.DirectionDown)
        screen.pressListKey(Key.DirectionCenter)

        screen.runOnIdle { assertEquals(listOf("trips"), opened) }
    }

    @Test
    fun callOpensTheSelectedBucket() {
        setScreen()

        screen.pressListKey(Key.Call)

        screen.runOnIdle { assertEquals(listOf("camera"), opened) }
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        setScreen()

        screen.pressListKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertListFocused()
    }

    @Test
    fun thePartialBannerSitsBetweenTheTabsAndTheList() {
        setScreen(AlbumsUiState(buckets = buckets, loading = false, partialAccess = true))
        screen.assertPartialBannerDisplayed()
        screen.assertListFocused()

        screen.pressListKey(Key.DirectionUp)
        screen.assertPartialBannerFocused()

        screen.pressPartialBannerKey(Key.DirectionCenter)
        screen.runOnIdle { assertEquals(1, selectMoreCalls) }

        screen.pressPartialBannerKey(Key.DirectionUp)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionDown)
        screen.assertListFocused()

        screen.pressListKey(Key.DirectionUp)
        screen.pressPartialBannerKey(Key.DirectionDown)
        screen.assertListFocused()

        screen.clickPartialBanner()
        screen.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun starOpensAnOpenOnlyMenuForTheSelectedBucket() {
        setScreen()

        screen.pressListKey(Key.Multiply)
        screen.assertTextDisplayed("1 Open")
        screen.assertHintBarAbsent()

        screen.pressNumberedMenuKey(Key.One)
        screen.runOnIdle { assertEquals(listOf("camera"), opened) }
    }

    @Test
    fun starMenuOffersSlideshowAndSelectingItDismissesTheMenu() {
        setScreen()

        screen.pressListKey(Key.Multiply)
        screen.assertTextDisplayed("1 Open")
        screen.assertTextDisplayed("2 Slideshow")

        screen.pressNumberedMenuKey(Key.Two)
        screen.waitForIdle()
        screen.assertTextAbsent("2 Slideshow")
        screen.runOnIdle {
            assertTrue(opened.isEmpty())
            assertEquals(listOf("camera"), slideshows)
        }
    }

    @Test
    fun hardwareStarOpensTheMenuAndPoundStaysUnclaimed() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)

        screen.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        screen.assertTextDisplayed("1 Open")
        screen.pressNumberedMenuKey(Key.One)
        screen.waitForIdle()
        screen.assertTextAbsent("1 Open")

        screen.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        screen.runOnIdle { assertEquals(listOf("camera", "camera"), opened) }
    }

    @Test
    fun hardwareShortcutsDoNotActBehindTheTabs() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)
        screen.pressListKey(Key.DirectionUp)

        screen.runOnIdle {
            assertFalse(controller.handleKey(HardwareKey.Star))
            assertFalse(controller.handleKey(HardwareKey.Call))
        }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun hintsAreHonestForTheListAndTabs() {
        setScreen()

        screen.assertHintExists("Call")
        screen.assertHintExists("*")
        screen.assertHintExists("▲")
        screen.assertHintExists("#")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")

        screen.pressListKey(Key.DirectionUp)
        screen.assertHintExists("▼")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")
        screen.assertHintAbsent("#")
    }

    @Test
    fun clearingTheListHandsFocusToTheEmptyState() {
        setScreen()
        screen.assertListFocused()

        state = AlbumsUiState(buckets = emptyList(), loading = false)
        screen.waitForIdle()

        screen.assertEmptyStateFocused()
        screen.pressEmptyStateKey(Key.DirectionUp)
        screen.assertTabsFocused()
    }

    @Test
    fun anEmptyAlbumListShowsAMessageAndStillReachesTheTabs() {
        setScreen(AlbumsUiState(buckets = emptyList(), loading = false))

        screen.assertEmptyStateDisplayed()
        screen.assertTextDisplayed("No albums match this view")
        screen.assertHintExists("#")
        screen.assertHintExists("*")
        screen.assertHintAbsent("OK")

        screen.pressEmptyStateKey(Key.DirectionUp)
        screen.assertTabsFocused()
    }

    @Test
    fun starOnAnEmptyAlbumListOpensTheGlobalActionsMenu() {
        val controller = AppController(Navigator())
        setScreen(AlbumsUiState(buckets = emptyList(), loading = false), controller = controller)

        screen.pressEmptyStateKey(Key.Multiply)
        screen.runOnIdle { assertEquals(1, emptyActionCalls) }

        screen.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        screen.runOnIdle { assertEquals(2, emptyActionCalls) }

        screen.clickHint("*")
        screen.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun aTabSwitchStartsOnTheStripAndSwitchingTabsReportsTheChoice() {
        setScreen(entryFocus = RootEntryFocus.Tabs)
        screen.assertTabsFocused()

        screen.pressTabsKey(Key.DirectionRight)
        screen.runOnIdle { assertEquals(listOf(RootTab.FAVORITES), tabs) }
    }

    @Test
    fun backExits() {
        setScreen()

        screen.pressBack()

        screen.runOnIdle { assertEquals(1, exitCalls) }
    }

    @Test
    fun poundOpensSearchFromTheAlbumListAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)
        screen.assertListFocused()

        screen.pressListKey(Key.Pound)
        screen.runOnIdle { assertEquals(1, searchCalls) }

        screen.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        screen.assertHintExists("#")
        screen.clickHint("#")
        assertEquals(3, searchCalls)
    }
}
