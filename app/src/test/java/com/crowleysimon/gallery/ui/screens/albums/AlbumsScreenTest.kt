package com.crowleysimon.gallery.ui.screens.albums

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.testing.galleryItem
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
    val composeRule = createAndroidComposeRule<ComponentActivity>()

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
        composeRule.setContent {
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
        composeRule.waitForIdle()
    }

    @Test
    fun theHeaderRowsAndCoverImagesRender() {
        setScreen()

        composeRule.onAllNodesWithText("Albums").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("3 albums", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Camera").assertIsDisplayed()
        composeRule.onNodeWithText("12 items").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Camera").assertIsDisplayed()
    }

    @Test
    fun okOpensTheSelectedBucketAndDownMovesTheSelection() {
        setScreen()
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionCenter) }

        composeRule.runOnIdle { assertEquals(listOf("trips"), opened) }
    }

    @Test
    fun callOpensTheSelectedBucket() {
        setScreen()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.Call) }

        composeRule.runOnIdle { assertEquals(listOf("camera"), opened) }
    }

    @Test
    fun upFromTheFirstRowReachesTheTabsAndDownReturns() {
        setScreen()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("albums-list").assertIsFocused()
    }

    @Test
    fun thePartialBannerSitsBetweenTheTabsAndTheList() {
        setScreen(AlbumsUiState(buckets = buckets, loading = false, partialAccess = true))
        composeRule.onNodeWithTag("partial-banner").assertIsDisplayed()
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(1, selectMoreCalls) }

        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("partial-banner").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        composeRule.onNodeWithTag("partial-banner").performClick()
        composeRule.runOnIdle { assertEquals(2, selectMoreCalls) }
    }

    @Test
    fun starOpensAnOpenOnlyMenuForTheSelectedBucket() {
        setScreen()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithText("1 Open").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.onNodeWithTag("numbered-menu").performKeyInput { pressKey(Key.One) }
        composeRule.runOnIdle { assertEquals(listOf("camera"), opened) }
    }

    @Test
    fun starMenuOffersSlideshowAndSelectingItDismissesTheMenu() {
        setScreen()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithText("1 Open").assertIsDisplayed()
        composeRule.onNodeWithText("2 Slideshow").assertIsDisplayed()

        composeRule.onNodeWithTag("numbered-menu").performKeyInput { pressKey(Key.Two) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 Slideshow").assertDoesNotExist()
        composeRule.runOnIdle {
            assertTrue(opened.isEmpty())
            assertEquals(listOf("camera"), slideshows)
        }
    }

    @Test
    fun hardwareStarOpensTheMenuAndPoundStaysUnclaimed() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        composeRule.onNodeWithText("1 Open").assertIsDisplayed()
        composeRule.onNodeWithTag("numbered-menu").performKeyInput { pressKey(Key.One) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 Open").assertDoesNotExist()

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        composeRule.runOnIdle { assertEquals(listOf("camera", "camera"), opened) }
    }

    @Test
    fun hardwareShortcutsDoNotActBehindTheTabs() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)
        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionUp) }

        composeRule.runOnIdle {
            assertFalse(controller.handleKey(HardwareKey.Star))
            assertFalse(controller.handleKey(HardwareKey.Call))
        }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun hintsAreHonestForTheListAndTabs() {
        setScreen()

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-▲").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("hint-▼").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-#").assertDoesNotExist()
    }

    @Test
    fun clearingTheListHandsFocusToTheEmptyState() {
        setScreen()
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        state = AlbumsUiState(buckets = emptyList(), loading = false)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("albums-empty").assertIsFocused()
        composeRule.onNodeWithTag("albums-empty").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
    }

    @Test
    fun anEmptyAlbumListShowsAMessageAndStillReachesTheTabs() {
        setScreen(AlbumsUiState(buckets = emptyList(), loading = false))

        composeRule.onNodeWithTag("albums-empty").assertIsDisplayed()
        composeRule.onNodeWithText("No albums match this view").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()

        composeRule.onNodeWithTag("albums-empty").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()
    }

    @Test
    fun starOnAnEmptyAlbumListOpensTheGlobalActionsMenu() {
        val controller = AppController(Navigator())
        setScreen(AlbumsUiState(buckets = emptyList(), loading = false), controller = controller)

        composeRule.onNodeWithTag("albums-empty").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(1, emptyActionCalls) }

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        composeRule.runOnIdle { assertEquals(2, emptyActionCalls) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(3, emptyActionCalls) }
    }

    @Test
    fun aTabSwitchStartsOnTheStripAndSwitchingTabsReportsTheChoice() {
        setScreen(entryFocus = RootEntryFocus.Tabs)
        composeRule.onNodeWithTag("tab-strip").assertIsFocused()

        composeRule.onNodeWithTag("tab-strip").performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.runOnIdle { assertEquals(listOf(RootTab.FAVORITES), tabs) }
    }

    @Test
    fun backExits() {
        setScreen()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.runOnIdle { assertEquals(1, exitCalls) }
    }

    @Test
    fun poundOpensSearchFromTheAlbumListAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(controller = controller)
        composeRule.onNodeWithTag("albums-list").assertIsFocused()

        composeRule.onNodeWithTag("albums-list").performKeyInput { pressKey(Key.Pound) }
        composeRule.runOnIdle { assertEquals(1, searchCalls) }

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-#").performClick()
        assertEquals(3, searchCalls)
    }
}
