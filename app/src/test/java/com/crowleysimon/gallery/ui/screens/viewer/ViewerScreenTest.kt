package com.crowleysimon.gallery.ui.screens.viewer

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.ZoomRules
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewerScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val items: List<MediaItem> = listOf(
        galleryItem(0, name = "Beach.jpg"),
        galleryItem(1, name = "Sunset.jpg"),
        galleryItem(2, name = "Forest.jpg"),
    )

    private var showViewer by mutableStateOf(true)
    private var state by mutableStateOf(
        ViewerUiState(
            item = items[0],
            index = 0,
            count = items.size,
            zoom = ZoomRules.fit(),
            chromeVisible = true,
            slideshow = false,
            loading = false,
        ),
    )
    private var closeCalls = 0
    private var anyKeyCalls = 0
    private var favoriteCalls = 0
    private val shared = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private val details = mutableListOf<String>()
    private lateinit var controller: AppController
    private var localView: View? = null

    private fun setScreen(initial: ViewerUiState = state) {
        state = initial
        controller = AppController(Navigator())
        composeRule.setContent {
            localView = LocalView.current
            GalleryTheme {
                if (showViewer) {
                    ViewerScreen(
                        state = state,
                        callbacks = ViewerCallbacks(
                            close = { closeCalls++ },
                            next = {
                                if (state.index + 1 < state.count) {
                                    state = state.copy(
                                        item = items[state.index + 1],
                                        index = state.index + 1,
                                        zoom = ZoomRules.fit(),
                                    )
                                }
                            },
                            previous = {
                                if (state.index > 0) {
                                    state = state.copy(
                                        item = items[state.index - 1],
                                        index = state.index - 1,
                                        zoom = ZoomRules.fit(),
                                    )
                                }
                            },
                            toggleZoom = {
                                state = state.copy(
                                    zoom = if (state.zoom.scale <= 1f) {
                                        ZoomRules.zoomIn(state.zoom)
                                    } else {
                                        ZoomRules.fit()
                                    },
                                )
                            },
                            pan = { dx, dy, viewportWidth, viewportHeight, imageWidth, imageHeight ->
                                state = state.copy(
                                    zoom = ZoomRules.pan(
                                        state = state.zoom,
                                        dx = dx,
                                        dy = dy,
                                        viewportWidth = viewportWidth,
                                        viewportHeight = viewportHeight,
                                        imageWidth = imageWidth,
                                        imageHeight = imageHeight,
                                    ),
                                )
                            },
                            rotate = {
                                state = state.copy(
                                    rotationQuarterTurns = (state.rotationQuarterTurns + 1) % 4,
                                    zoom = ZoomRules.fit(),
                                )
                            },
                            toggleChrome = {
                                state = state.copy(chromeVisible = !state.chromeVisible)
                            },
                            toggleSlideshow = {
                                state = if (state.slideshow) {
                                    state.copy(slideshow = false, chromeVisible = true)
                                } else {
                                    state.copy(slideshow = true, chromeVisible = false)
                                }
                            },
                            toggleFavorite = {
                                favoriteCalls++
                                state = state.copy(isFavorite = !state.isFavorite)
                            },
                            onAnyKey = {
                                anyKeyCalls++
                                if (state.slideshow) {
                                    state = state.copy(slideshow = false, chromeVisible = true)
                                }
                            },
                            togglePlayPause = {},
                            seekBy = {},
                            onShare = { shared += it },
                            onDelete = { deleted += it },
                            onDetails = { details += it },
                        ),
                        controller = controller,
                        clock = clock,
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun fitLeftAndRightMoveBetweenItems() {
        setScreen()
        composeRule.onNodeWithTag("viewer-root").assertIsFocused()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(1, state.index)
        assertEquals("Sunset.jpg", state.item?.name)

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(0, state.index)
    }

    @Test
    fun upZoomsAndOkTogglesChromeAtFit() {
        setScreen()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionCenter) }
        assertFalse(state.chromeVisible)
        composeRule.onNodeWithTag("viewer-chrome").assertDoesNotExist()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionCenter) }
        assertTrue(state.chromeVisible)
        composeRule.onNodeWithTag("viewer-chrome").assertIsDisplayed()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionUp) }
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun zoomedOkFitsAndDpadPans() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionRight) }
        assertTrue(state.zoom.offsetX < 0f)
        val pannedX = state.zoom.offsetX

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionDown) }
        assertTrue(state.zoom.offsetY < 0f)
        assertEquals(pannedX, state.zoom.offsetX, 0f)

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionCenter) }
        assertEquals(ZoomRules.fit(), state.zoom)
    }

    @Test
    fun pagingAtAPanEdgeResetsZoom() {
        setScreen(
            initial = state.copy(
                // offsetX <= -maxX is the content's right edge: Right pages next.
                zoom = ZoomRules.zoomIn(ZoomRules.fit()).copy(offsetX = -10_000f),
            ),
        )

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionRight) }
        assertEquals(1, state.index)
        assertEquals(ZoomRules.fit(), state.zoom)

        composeRule.runOnIdle {
            state = state.copy(
                // offsetX >= +maxX is the content's left edge: Left pages previous.
                zoom = ZoomRules.zoomIn(ZoomRules.fit()).copy(offsetX = 10_000f),
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionLeft) }
        assertEquals(0, state.index)
        assertEquals(ZoomRules.fit(), state.zoom)
    }

    @Test
    fun tappingTheSlideshowBackHintStopsWithoutClosing() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        composeRule.onNodeWithTag("hint-Back").performClick()

        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
        assertEquals(0, closeCalls)
    }

    @Test
    fun poundDoesNotRotateAndLeavesZoomAlone() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertEquals(0, state.rotationQuarterTurns)
        // Opening Search is not a photo action; the zoom must survive it.
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun rotateLivesInTheActionsMenu() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithText("6 Rotate").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer-actions-dialog").performKeyInput { pressKey(Key.Six) }
        composeRule.runOnIdle {
            assertEquals(1, state.rotationQuarterTurns)
            assertEquals(ZoomRules.fit(), state.zoom)
        }
    }

    @Test
    fun hardwareCallTogglesSlideshowAndPoundStopsItFirst() {
        setScreen()

        assertTrue(controller.handleKey(HardwareKey.Call))
        assertTrue(state.slideshow)
        assertFalse(state.chromeVisible)

        assertTrue(controller.handleKey(HardwareKey.Call))
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)

        assertTrue(controller.handleKey(HardwareKey.Call))
        assertTrue(controller.handleKey(HardwareKey.Pound))
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
        assertEquals(0, state.rotationQuarterTurns)
        assertEquals(1, anyKeyCalls)

        assertTrue(controller.handleKey(HardwareKey.Star))
        composeRule.onNodeWithText("1 Favorite").assertIsDisplayed()
    }

    @Test
    fun hintsFollowFitZoomedAndSlideshowStates() {
        setScreen()

        composeRule.onNodeWithTag("hint-←→").assertExists()
        composeRule.onNodeWithTag("hint-↑").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithText("Search").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-*").assertExists()
        // OK toggles chrome at fit; the zoomed branch relabels it Fit.
        composeRule.onNodeWithTag("hint-OK").assertExists()

        composeRule.onNodeWithTag("hint-↑").performClick()
        assertEquals(2f, state.zoom.scale, 0f)
        composeRule.onNodeWithTag("hint-OK").assertExists()
        composeRule.onNodeWithTag("hint-D-pad").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithText("Search").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-↑").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()

        composeRule.onNodeWithTag("hint-OK").performClick()
        assertEquals(ZoomRules.fit(), state.zoom)

        composeRule.runOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer-chrome").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-←→").assertExists()
        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertExists()
        composeRule.onNodeWithTag("hint-*").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()

        composeRule.onNodeWithTag("hint-Call").performClick()
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
    }

    @Test
    fun externalViewerHidesSlideshowAndItemHints() {
        val video = items[0].copy(type = MediaType.VIDEO)
        setScreen(initial = state.copy(isExternal = true))

        // External fit image: Item and Slideshow hints are hidden; remaining hints stay.
        composeRule.onNodeWithTag("hint-←→").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertExists()
        composeRule.onNodeWithTag("hint-↑").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()

        // External zoomed image: Slideshow hint is hidden; remaining hints stay.
        composeRule.runOnIdle {
            state = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit()))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-←→").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertExists()
        composeRule.onNodeWithTag("hint-D-pad").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()

        // External video: Item (↑↓) hint is hidden, Seek (←→) and remaining hints stay.
        composeRule.runOnIdle {
            state = state.copy(item = video, zoom = ZoomRules.fit())
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hint-↑↓").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK/Call").assertExists()
        composeRule.onNodeWithTag("hint-←→").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()

        // Non-external still shows Item and Slideshow hints across video, fit, and zoomed.
        composeRule.runOnIdle {
            state = state.copy(isExternal = false)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hint-↑↓").assertExists()
        composeRule.onNodeWithTag("hint-←→").assertExists()

        composeRule.runOnIdle {
            state = state.copy(item = items[0], zoom = ZoomRules.fit())
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hint-←→").assertExists()
        composeRule.onNodeWithTag("hint-Call").assertExists()

        composeRule.runOnIdle {
            state = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit()))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hint-Call").assertExists()
    }

    @Test
    fun upWhileSlideshowStopsItThenZooms() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionUp) }

        assertEquals(1, anyKeyCalls)
        assertFalse(state.slideshow)
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun leftAndRightWhileSlideshowKeepItRunning() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.DirectionRight) }

        assertEquals(0, anyKeyCalls)
        assertTrue(state.slideshow)
        assertEquals(1, state.index)
    }

    @Test
    fun backStopsSlideshowBeforeClosing() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(state.slideshow)
        assertEquals(0, closeCalls)

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
    }

    @Test
    fun theChromeShowsTheNameAndDate() {
        setScreen()

        composeRule.onNodeWithTag("viewer-image").assertExists()
        composeRule.onNodeWithTag("viewer-chrome").assertIsDisplayed()
        composeRule.onNodeWithText("Beach.jpg").assertIsDisplayed()
        composeRule.onNodeWithText(Formatters.date(items[0].timelineAtEpochSec, clock))
            .assertIsDisplayed()
    }

    @Test
    fun leavingTheScreenClearsTheHardwareOverride() {
        setScreen()
        assertTrue(controller.handleKey(HardwareKey.Call))

        composeRule.runOnIdle { showViewer = false }
        composeRule.waitForIdle()

        assertFalse(controller.handleKey(HardwareKey.Call))
    }

    @Test
    fun starOpensTheViewerActionsWithFavoriteShareDeleteDetailsAndSlideshow() {
        setScreen()
        composeRule.onNodeWithTag("hint-*").assertExists()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }

        composeRule.onNodeWithTag("viewer-actions-dialog").assertIsFocused()
        composeRule.onNodeWithText("1 Favorite").assertIsDisplayed()
        composeRule.onNodeWithText("2 Share").assertIsDisplayed()
        composeRule.onNodeWithText("3 Delete").assertIsDisplayed()
        composeRule.onNodeWithText("4 Details").assertIsDisplayed()
        composeRule.onNodeWithText("5 Slideshow").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
    }

    @Test
    fun actionsMenuRendersInCompositionWithAnExplicitCancelHint() {
        setScreen()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }

        val viewerRoot = composeRule.onNodeWithTag("viewer-root").fetchSemanticsNode().root
        val menuRoot = composeRule.onNodeWithTag("viewer-actions-dialog").fetchSemanticsNode().root
        assertSame(viewerRoot, menuRoot)
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun aFavoritePhotoShowsUnfavoriteAndTogglesIt() {
        setScreen(initial = state.copy(isFavorite = true))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithText("1 Unfavorite").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer-actions-dialog").performKeyInput { pressKey(Key.One) }
        composeRule.waitForIdle()

        assertEquals(1, favoriteCalls)
        assertFalse(state.isFavorite)
        composeRule.onNodeWithTag("viewer-actions-dialog").assertDoesNotExist()
    }

    @Test
    fun shareDeleteAndDetailsRunForTheCurrentItem() {
        setScreen()

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithTag("viewer-actions-dialog").performKeyInput { pressKey(Key.Two) }
        composeRule.runOnIdle { assertEquals(listOf(items[0].uri), shared) }

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithTag("viewer-actions-dialog").performKeyInput { pressKey(Key.Three) }
        composeRule.runOnIdle { assertEquals(listOf(items[0].uri), deleted) }

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }
        composeRule.onNodeWithTag("viewer-actions-dialog").performKeyInput { pressKey(Key.Four) }
        composeRule.runOnIdle { assertEquals(listOf(items[0].uri), details) }
    }

    @Test
    fun aVideoHasNoSlideshowAction() {
        val video = items[0].copy(type = com.crowleysimon.gallery.domain.MediaType.VIDEO)
        setScreen(initial = state.copy(item = video))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }

        composeRule.onNodeWithText("1 Favorite").assertIsDisplayed()
        composeRule.onNodeWithText("Slideshow").assertDoesNotExist()
    }

    @Test
    fun hardwareStarOpensTheOverlayAndCallAndPoundAreInertWhileItIsOpen() {
        setScreen()
        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Star)) }
        composeRule.onNodeWithTag("viewer-actions-dialog").assertIsDisplayed()

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Call))
            assertTrue(controller.handleKey(HardwareKey.Pound))
        }
        assertFalse(state.slideshow)
        assertEquals(0, state.rotationQuarterTurns)
        assertEquals(0, closeCalls)
    }

    @Test
    fun backDismissesTheActionsWithoutClosingTheViewer() {
        setScreen()
        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("viewer-actions-dialog").assertDoesNotExist()
        assertEquals(0, closeCalls)
        composeRule.onNodeWithTag("viewer-root").assertIsDisplayed()
    }

    @Test
    fun starWhileSlideshowRunsStopsItBeforeOpeningTheMenu() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        composeRule.onNodeWithTag("viewer-root").performKeyInput { pressKey(Key.Multiply) }

        assertFalse(state.slideshow)
        assertEquals(1, anyKeyCalls)
        composeRule.onNodeWithText("1 Favorite").assertIsDisplayed()
    }

    @Test
    fun theScreenStaysOnWhileSlideshowRunsAndClearsOnStopOrDisposal() {
        setScreen()
        composeRule.runOnIdle { assertFalse(localView!!.keepScreenOn) }

        composeRule.runOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertTrue(localView!!.keepScreenOn) }

        composeRule.runOnIdle {
            state = state.copy(slideshow = false, chromeVisible = true)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertFalse(localView!!.keepScreenOn) }

        composeRule.runOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertTrue(localView!!.keepScreenOn) }

        composeRule.runOnIdle { showViewer = false }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertFalse(localView!!.keepScreenOn) }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewerRouteSlideshowLifecycleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val main = MainDispatcherRule()

    private class TestOwner : LifecycleOwner {
        override val lifecycle: LifecycleRegistry = LifecycleRegistry(this)
    }

    private val owner = TestOwner()
    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    private fun createViewModel(items: List<MediaItem>): ViewerViewModel {
        val file = File(
            System.getProperty("java.io.tmpdir"),
            "viewer-slideshow-${UUID.randomUUID()}.preferences_pb",
        )
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        return ViewerViewModel(
            repository = FakeMediaRepository(items),
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            settings = SettingsStore(dataStore),
            ioDispatcher = main.testDispatcher,
            videoPlayers = FakeVideoPlayerFactory(),
            deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
            messageStore = MessageStore(),
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun stoppingStopsSlideshowAndHaltsTheTicker() {
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val items = listOf(
            galleryItem(0, name = "Beach.jpg"),
            galleryItem(1, name = "Sunset.jpg"),
            galleryItem(2, name = "Forest.jpg"),
        )
        val viewModel = createViewModel(items)
        val controller = AppController(Navigator())
        var localView: View? = null

        composeRule.setContent {
            localView = LocalView.current
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                GalleryTheme {
                    ViewerRoute(
                        screen = Screen.Viewer(
                            uri = items[0].uri,
                            source = ViewerSource.photos(),
                            startSlideshow = true,
                        ),
                        controller = controller,
                        onClose = {},
                        onShare = {},
                        onDelete = {},
                        onDetails = {},
                        viewModel = viewModel,
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.runCurrent()
            viewModel.state.value.slideshow
        }
        composeRule.waitForIdle()
        assertEquals(0, viewModel.state.value.index)
        composeRule.runOnIdle { assertTrue(localView!!.keepScreenOn) }

        composeRule.runOnIdle {
            // Lifecycle has no STOPPED state: CREATED is the state after ON_STOP.
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()

        assertFalse(viewModel.state.value.slideshow)
        assertTrue(viewModel.state.value.chromeVisible)

        main.testDispatcher.scheduler.advanceTimeBy(60_000L)
        main.testDispatcher.scheduler.runCurrent()
        assertEquals(0, viewModel.state.value.index)

        // Returning to the foreground resumes state collection and clears keepScreenOn.
        composeRule.runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertFalse(localView!!.keepScreenOn) }
    }

    @Test
    fun stoppingWithoutSlideshowPreservesHiddenChrome() {
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val items = listOf(galleryItem(0, name = "Beach.jpg"))
        val viewModel = createViewModel(items)
        val controller = AppController(Navigator())

        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                GalleryTheme {
                    ViewerRoute(
                        screen = Screen.Viewer(
                            uri = items[0].uri,
                            source = ViewerSource.photos(),
                        ),
                        controller = controller,
                        onClose = {},
                        onShare = {},
                        onDelete = {},
                        onDetails = {},
                        viewModel = viewModel,
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.runCurrent()
            !viewModel.state.value.loading
        }
        viewModel.toggleChrome()
        assertFalse(viewModel.state.value.chromeVisible)

        composeRule.runOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()

        assertFalse(viewModel.state.value.slideshow)
        assertFalse(viewModel.state.value.chromeVisible)
    }
}
