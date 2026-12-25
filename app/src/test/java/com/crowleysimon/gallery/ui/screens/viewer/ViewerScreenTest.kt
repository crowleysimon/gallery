package com.crowleysimon.gallery.ui.screens.viewer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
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
import com.crowleysimon.gallery.testing.robots.viewer.ViewerRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.Screen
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
    val viewer = ViewerRobot()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val items: List<MediaItem> = listOf(
        galleryItem(0, name = "Beach.jpg"),
        galleryItem(1, name = "Sunset.jpg"),
        galleryItem(2, name = "Forest.jpg"),
    )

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

    private fun setScreen(initial: ViewerUiState = state) {
        state = initial
        controller = AppController(Navigator())
        viewer.showViewer(
            state = { state },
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
    }

    @Test
    fun fitLeftAndRightMoveBetweenItems() {
        setScreen()
        viewer.assertViewerFocused()

        viewer.pressViewerKey(Key.DirectionRight)
        assertEquals(1, state.index)
        assertEquals("Sunset.jpg", state.item?.name)

        viewer.pressViewerKey(Key.DirectionLeft)
        assertEquals(0, state.index)
    }

    @Test
    fun upZoomsAndOkTogglesChromeAtFit() {
        setScreen()

        viewer.pressViewerKey(Key.DirectionCenter)
        assertFalse(state.chromeVisible)
        viewer.assertChromeAbsent()

        viewer.pressViewerKey(Key.DirectionCenter)
        assertTrue(state.chromeVisible)
        viewer.assertChromeDisplayed()

        viewer.pressViewerKey(Key.DirectionUp)
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun zoomedOkFitsAndDpadPans() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        viewer.pressViewerKey(Key.DirectionRight)
        assertTrue(state.zoom.offsetX < 0f)
        val pannedX = state.zoom.offsetX

        viewer.pressViewerKey(Key.DirectionDown)
        assertTrue(state.zoom.offsetY < 0f)
        assertEquals(pannedX, state.zoom.offsetX, 0f)

        viewer.pressViewerKey(Key.DirectionCenter)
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

        viewer.pressViewerKey(Key.DirectionRight)
        assertEquals(1, state.index)
        assertEquals(ZoomRules.fit(), state.zoom)

        viewer.updateOnIdle {
            state = state.copy(
                // offsetX >= +maxX is the content's left edge: Left pages previous.
                zoom = ZoomRules.zoomIn(ZoomRules.fit()).copy(offsetX = 10_000f),
            )
        }
        viewer.settle()
        viewer.pressViewerKey(Key.DirectionLeft)
        assertEquals(0, state.index)
        assertEquals(ZoomRules.fit(), state.zoom)
    }

    @Test
    fun tappingTheSlideshowBackHintStopsWithoutClosing() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        viewer.clickHint("Back")

        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
        assertEquals(0, closeCalls)
    }

    @Test
    fun poundDoesNotRotateAndLeavesZoomAlone() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Pound))
        assertEquals(0, state.rotationQuarterTurns)
        // Opening Search is not a photo action; the zoom must survive it.
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun rotateLivesInTheActionsMenu() {
        setScreen(initial = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit())))

        viewer.pressViewerKey(Key.Multiply)
        viewer.assertViewerTextDisplayed("6 Rotate")
        viewer.pressActionsKey(Key.Six)
        viewer.updateOnIdle {
            assertEquals(1, state.rotationQuarterTurns)
            assertEquals(ZoomRules.fit(), state.zoom)
        }
    }

    @Test
    fun hardwareCallTogglesSlideshowAndPoundStopsItFirst() {
        setScreen()

        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Call))
        assertTrue(state.slideshow)
        assertFalse(state.chromeVisible)

        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Call))
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)

        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Call))
        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Pound))
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
        assertEquals(0, state.rotationQuarterTurns)
        assertEquals(1, anyKeyCalls)

        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Star))
        viewer.assertViewerTextDisplayed("1 Favorite")
    }

    @Test
    fun hintsFollowFitZoomedAndSlideshowStates() {
        setScreen()

        viewer.assertHintPresent("←→")
        viewer.assertHintPresent("↑")
        viewer.assertHintPresent("#")
        viewer.assertViewerTextDisplayed("Search")
        viewer.assertHintPresent("Call")
        viewer.assertHintAbsent("Back")
        viewer.assertHintPresent("*")
        // OK toggles chrome at fit; the zoomed branch relabels it Fit.
        viewer.assertHintPresent("OK")

        viewer.clickHint("↑")
        assertEquals(2f, state.zoom.scale, 0f)
        viewer.assertHintPresent("OK")
        viewer.assertHintPresent("D-pad")
        viewer.assertHintPresent("*")
        viewer.assertHintPresent("#")
        viewer.assertViewerTextDisplayed("Search")
        viewer.assertHintAbsent("↑")
        viewer.assertHintAbsent("Back")

        viewer.clickHint("OK")
        assertEquals(ZoomRules.fit(), state.zoom)

        viewer.updateOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        viewer.settle()
        viewer.assertChromeAbsent()
        viewer.assertHintPresent("←→")
        viewer.assertHintPresent("Call")
        viewer.assertHintPresent("Back")
        viewer.assertHintAbsent("*")
        viewer.assertHintAbsent("OK")

        viewer.clickHint("Call")
        assertFalse(state.slideshow)
        assertTrue(state.chromeVisible)
    }

    @Test
    fun externalViewerHidesSlideshowAndItemHints() {
        val video = items[0].copy(type = MediaType.VIDEO)
        setScreen(initial = state.copy(isExternal = true))

        // External fit image: Item and Slideshow hints are hidden; remaining hints stay.
        viewer.assertHintAbsent("←→")
        viewer.assertHintAbsent("Call")
        viewer.assertHintPresent("OK")
        viewer.assertHintPresent("↑")
        viewer.assertHintPresent("#")
        viewer.assertHintPresent("*")

        // External zoomed image: Slideshow hint is hidden; remaining hints stay.
        viewer.updateOnIdle {
            state = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit()))
        }
        viewer.settle()
        viewer.assertHintAbsent("Call")
        viewer.assertHintAbsent("←→")
        viewer.assertHintPresent("OK")
        viewer.assertHintPresent("D-pad")
        viewer.assertHintPresent("#")
        viewer.assertHintPresent("*")

        // External video: Item (↑↓) hint is hidden, Seek (←→) and remaining hints stay.
        viewer.updateOnIdle {
            state = state.copy(item = video, zoom = ZoomRules.fit())
        }
        viewer.settle()
        viewer.assertHintAbsent("↑↓")
        viewer.assertHintAbsent("Call")
        viewer.assertHintPresent("OK/Call")
        viewer.assertHintPresent("←→")
        viewer.assertHintPresent("#")
        viewer.assertHintPresent("*")

        // Non-external still shows Item and Slideshow hints across video, fit, and zoomed.
        viewer.updateOnIdle {
            state = state.copy(isExternal = false)
        }
        viewer.settle()
        viewer.assertHintPresent("↑↓")
        viewer.assertHintPresent("←→")

        viewer.updateOnIdle {
            state = state.copy(item = items[0], zoom = ZoomRules.fit())
        }
        viewer.settle()
        viewer.assertHintPresent("←→")
        viewer.assertHintPresent("Call")

        viewer.updateOnIdle {
            state = state.copy(zoom = ZoomRules.zoomIn(ZoomRules.fit()))
        }
        viewer.settle()
        viewer.assertHintPresent("Call")
    }

    @Test
    fun upWhileSlideshowStopsItThenZooms() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        viewer.pressViewerKey(Key.DirectionUp)

        assertEquals(1, anyKeyCalls)
        assertFalse(state.slideshow)
        assertEquals(2f, state.zoom.scale, 0f)
    }

    @Test
    fun leftAndRightWhileSlideshowKeepItRunning() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        viewer.pressViewerKey(Key.DirectionRight)

        assertEquals(0, anyKeyCalls)
        assertTrue(state.slideshow)
        assertEquals(1, state.index)
    }

    @Test
    fun backStopsSlideshowBeforeClosing() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        viewer.pressBack()
        assertFalse(state.slideshow)
        assertEquals(0, closeCalls)

        viewer.pressBack()
        assertEquals(1, closeCalls)
    }

    @Test
    fun theChromeShowsTheNameAndDate() {
        setScreen()

        viewer.assertPhotoPresent()
        viewer.assertChromeDisplayed()
        viewer.assertViewerTextDisplayed("Beach.jpg")
        viewer.assertViewerTextDisplayed(Formatters.date(items[0].timelineAtEpochSec, clock))
    }

    @Test
    fun leavingTheScreenClearsTheHardwareOverride() {
        setScreen()
        assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Call))

        viewer.removeViewer()

        assertFalse(viewer.handleHardwareKey(controller, HardwareKey.Call))
    }

    @Test
    fun starOpensTheViewerActionsWithFavoriteShareDeleteDetailsAndSlideshow() {
        setScreen()
        viewer.assertHintPresent("*")

        viewer.pressViewerKey(Key.Multiply)

        viewer.assertActionsFocused()
        viewer.assertViewerTextDisplayed("1 Favorite")
        viewer.assertViewerTextDisplayed("2 Share")
        viewer.assertViewerTextDisplayed("3 Delete")
        viewer.assertViewerTextDisplayed("4 Details")
        viewer.assertViewerTextDisplayed("5 Slideshow")
        viewer.assertHintBarAbsent()
    }

    @Test
    fun actionsMenuRendersInCompositionWithAnExplicitCancelHint() {
        setScreen()

        viewer.pressViewerKey(Key.Multiply)

        viewer.assertActionsShareViewerCompositionRoot()
        viewer.assertViewerTextDisplayed("Cancel")
    }

    @Test
    fun aFavoritePhotoShowsUnfavoriteAndTogglesIt() {
        setScreen(initial = state.copy(isFavorite = true))

        viewer.pressViewerKey(Key.Multiply)
        viewer.assertViewerTextDisplayed("1 Unfavorite")
        viewer.pressActionsKey(Key.One)
        viewer.settle()

        assertEquals(1, favoriteCalls)
        assertFalse(state.isFavorite)
        viewer.assertActionsAbsent()
    }

    @Test
    fun shareDeleteAndDetailsRunForTheCurrentItem() {
        setScreen()

        viewer.pressViewerKey(Key.Multiply)
        viewer.pressActionsKey(Key.Two)
        viewer.updateOnIdle { assertEquals(listOf(items[0].uri), shared) }

        viewer.pressViewerKey(Key.Multiply)
        viewer.pressActionsKey(Key.Three)
        viewer.updateOnIdle { assertEquals(listOf(items[0].uri), deleted) }

        viewer.pressViewerKey(Key.Multiply)
        viewer.pressActionsKey(Key.Four)
        viewer.updateOnIdle { assertEquals(listOf(items[0].uri), details) }
    }

    @Test
    fun aVideoHasNoSlideshowAction() {
        val video = items[0].copy(type = com.crowleysimon.gallery.domain.MediaType.VIDEO)
        setScreen(initial = state.copy(item = video))

        viewer.pressViewerKey(Key.Multiply)

        viewer.assertViewerTextDisplayed("1 Favorite")
        viewer.assertViewerTextAbsent("Slideshow")
    }

    @Test
    fun hardwareStarOpensTheOverlayAndCallAndPoundAreInertWhileItIsOpen() {
        setScreen()
        viewer.updateOnIdle { assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Star)) }
        viewer.assertActionsDisplayed()

        viewer.updateOnIdle {
            assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Call))
            assertTrue(viewer.handleHardwareKey(controller, HardwareKey.Pound))
        }
        assertFalse(state.slideshow)
        assertEquals(0, state.rotationQuarterTurns)
        assertEquals(0, closeCalls)
    }

    @Test
    fun backDismissesTheActionsWithoutClosingTheViewer() {
        setScreen()
        viewer.pressViewerKey(Key.Multiply)

        viewer.pressBack()

        viewer.assertActionsAbsent()
        assertEquals(0, closeCalls)
        viewer.assertViewerDisplayed()
    }

    @Test
    fun starWhileSlideshowRunsStopsItBeforeOpeningTheMenu() {
        setScreen(initial = state.copy(slideshow = true, chromeVisible = false))

        viewer.pressViewerKey(Key.Multiply)

        assertFalse(state.slideshow)
        assertEquals(1, anyKeyCalls)
        viewer.assertViewerTextDisplayed("1 Favorite")
    }

    @Test
    fun theScreenStaysOnWhileSlideshowRunsAndClearsOnStopOrDisposal() {
        setScreen()
        assertFalse(viewer.isKeepingScreenOn())

        viewer.updateOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        viewer.settle()
        assertTrue(viewer.isKeepingScreenOn())

        viewer.updateOnIdle {
            state = state.copy(slideshow = false, chromeVisible = true)
        }
        viewer.settle()
        assertFalse(viewer.isKeepingScreenOn())

        viewer.updateOnIdle {
            state = state.copy(slideshow = true, chromeVisible = false)
        }
        viewer.settle()
        assertTrue(viewer.isKeepingScreenOn())

        viewer.removeViewer()
        assertFalse(viewer.isKeepingScreenOn())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewerRouteSlideshowLifecycleTest {
    @get:Rule
    val viewer = ViewerRobot()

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
        viewer.showSlideshowRoute(
            screen = Screen.Viewer(
                uri = items[0].uri,
                source = ViewerSource.photos(),
                startSlideshow = true,
            ),
            controller = controller,
            owner = owner,
            viewModel = viewModel,
            captureHostView = true,
        )

        viewer.waitUntil(5_000L) {
            main.testDispatcher.scheduler.runCurrent()
            viewModel.state.value.slideshow
        }
        viewer.settle()
        assertEquals(0, viewModel.state.value.index)
        assertTrue(viewer.isKeepingScreenOn())

        viewer.updateOnIdle {
            // Lifecycle has no STOPPED state: CREATED is the state after ON_STOP.
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        viewer.settle()

        assertFalse(viewModel.state.value.slideshow)
        assertTrue(viewModel.state.value.chromeVisible)

        main.testDispatcher.scheduler.advanceTimeBy(60_000L)
        main.testDispatcher.scheduler.runCurrent()
        assertEquals(0, viewModel.state.value.index)

        // Returning to the foreground resumes state collection and clears keepScreenOn.
        viewer.updateOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        viewer.settle()
        assertFalse(viewer.isKeepingScreenOn())
    }

    @Test
    fun stoppingWithoutSlideshowPreservesHiddenChrome() {
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val items = listOf(galleryItem(0, name = "Beach.jpg"))
        val viewModel = createViewModel(items)
        val controller = AppController(Navigator())

        viewer.showSlideshowRoute(
            screen = Screen.Viewer(
                uri = items[0].uri,
                source = ViewerSource.photos(),
            ),
            controller = controller,
            owner = owner,
            viewModel = viewModel,
            captureHostView = false,
        )

        viewer.waitUntil(5_000L) {
            main.testDispatcher.scheduler.runCurrent()
            !viewModel.state.value.loading
        }
        viewModel.toggleChrome()
        assertFalse(viewModel.state.value.chromeVisible)

        viewer.updateOnIdle {
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        viewer.settle()

        assertFalse(viewModel.state.value.slideshow)
        assertFalse(viewModel.state.value.chromeVisible)
    }
}
