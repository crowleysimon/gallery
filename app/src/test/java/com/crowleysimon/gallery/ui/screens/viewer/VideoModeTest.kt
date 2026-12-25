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
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.ZoomRules
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.FakeVideoPlayer
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.viewer.VideoViewerRobot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.viewerForGridCall
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val videoClock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

private fun video(index: Int, name: String = "clip-$index.mp4"): MediaItem =
    galleryItem(index, name = name, type = MediaType.VIDEO, durationMs = 65_000)

private fun photo(index: Int, name: String = "photo-$index.jpg"): MediaItem =
    galleryItem(index, name = name)

@OptIn(ExperimentalCoroutinesApi::class)
class VideoModeViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    private fun newSettings(): SettingsStore {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        return SettingsStore(dataStore)
    }

    private fun newViewModel(
        repository: MediaRepository,
        factory: FakeVideoPlayerFactory = FakeVideoPlayerFactory(),
        settings: SettingsStore = newSettings(),
        ioDispatcher: CoroutineDispatcher = main.testDispatcher,
    ) = ViewerViewModel(
        repository = repository,
        favorites = FavoritesRepository(FakeFavoriteDao(), videoClock),
        settings = settings,
        ioDispatcher = ioDispatcher,
        videoPlayers = factory,
        deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
        messageStore = MessageStore(),
    )

    private fun TestScope.awaitUntil(
        message: String = "state did not settle",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(5)
        }
        advanceUntilIdle()
        assertTrue(message, predicate())
    }

    private fun TestScope.advanceTicksUntil(
        message: String = "slideshow did not advance",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            advanceTimeBy(1_000)
            runCurrent()
            Thread.sleep(5)
        }
        assertTrue(message, predicate())
    }

    @Test
    fun aVideoOpensPausedWithOkAndPlaysWithAutoplay() = runTest(main.testDispatcher) {
        val item = video(0)
        val repository = FakeMediaRepository(listOf(item))
        val pausedFactory = FakeVideoPlayerFactory()
        val pausedModel = newViewModel(repository, pausedFactory)

        pausedModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { pausedFactory.latest != null && !pausedModel.state.value.loading }
        advanceUntilIdle()

        val pausedPlayer = pausedFactory.latest!!
        assertEquals(item.uri, pausedPlayer.mediaUri)
        assertEquals(listOf("setMedia:${item.uri}", "pause"), pausedPlayer.calls)
        assertFalse(pausedModel.state.value.video.isPlaying)
        assertSame(pausedPlayer, pausedModel.currentVideoPlayer.value)

        val playingFactory = FakeVideoPlayerFactory()
        val playingModel = newViewModel(repository, playingFactory)
        playingModel.start(ViewerSource.photos(), item.uri, autoplayVideo = true)
        awaitUntil { playingFactory.latest != null && !playingModel.state.value.loading }
        advanceUntilIdle()

        assertTrue(playingModel.state.value.video.isPlaying)
        assertTrue(playingModel.state.value.video.playWhenReady)
        assertTrue(playingFactory.latest!!.calls.contains("play"))
    }

    @Test
    fun okAndCallTogglePlayback() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        advanceUntilIdle()

        viewModel.togglePlayPause()
        assertTrue(viewModel.state.value.video.playWhenReady)
        assertTrue(viewModel.state.value.video.isPlaying)
        viewModel.togglePlayPause()
        assertFalse(viewModel.state.value.video.playWhenReady)
        assertFalse(viewModel.state.value.video.isPlaying)

        assertEquals(listOf("toggle", "toggle"), factory.latest!!.calls.takeLast(2))
    }

    @Test
    fun togglePausesWhileBufferingEvenThoughIsPlayingIsFalse() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val player = factory.latest!!

        player.setBuffering()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.video.isPlaying)
        assertTrue(viewModel.state.value.video.playWhenReady)
        assertFalse(viewModel.state.value.video.ready)

        viewModel.togglePlayPause()

        assertFalse(viewModel.state.value.video.playWhenReady)
        assertTrue(player.calls.contains("toggle"))
    }

    @Test
    fun toggleReplaysAnEndedVideoAndClearsEnded() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri, autoplayVideo = true)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val player = factory.latest!!

        player.end()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.video.ended)
        assertFalse(viewModel.state.value.video.isPlaying)

        viewModel.togglePlayPause()

        val state = viewModel.state.value.video
        assertFalse(state.ended)
        assertTrue(state.playWhenReady)
        assertTrue(state.isPlaying)
        assertEquals(0L, state.positionMs)
    }

    @Test
    fun seekingBeforeTheDurationIsKnownForwardsTheDelta() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory { FakeVideoPlayer(durationMs = 0) }
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val player = factory.latest!!

        viewModel.seekBy(10_000)

        assertEquals(10_000L, player.state.value.positionMs)
        assertTrue(player.calls.contains("seekBy:10000"))
    }

    @Test
    fun landingOnAVideoRestoresHiddenChrome() = runTest(main.testDispatcher) {
        val items = listOf(photo(0), video(1))
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory)
        viewModel.start(ViewerSource.photos(), items[0].uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleChrome()
        assertFalse(viewModel.state.value.chromeVisible)

        viewModel.next()
        advanceUntilIdle()

        assertEquals(MediaType.VIDEO, viewModel.state.value.item?.type)
        assertTrue(viewModel.state.value.chromeVisible)
    }

    @Test
    fun seekingForwardsToThePlayer() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }

        viewModel.seekBy(-10_000)
        viewModel.seekBy(10_000)

        val calls = factory.latest!!.calls
        assertTrue(calls.contains("seekBy:-10000"))
        assertTrue(calls.contains("seekBy:10000"))
    }

    @Test
    fun navigationPreparesVideoItemsPausedAndReleasesOldPlayers() = runTest(main.testDispatcher) {
        val items = listOf(video(0), video(1), video(2))
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory)
        viewModel.start(ViewerSource.photos(), items[0].uri, autoplayVideo = true)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        advanceUntilIdle()
        val firstPlayer = factory.latest!!
        assertTrue(firstPlayer.state.value.isPlaying)

        viewModel.next()
        awaitUntil("the second player was not created") { factory.createCount == 2 }
        advanceUntilIdle()

        assertTrue(firstPlayer.released)
        assertEquals(items[1].uri, factory.latest!!.mediaUri)
        assertTrue(factory.latest!!.calls.contains("pause"))
        assertFalse(viewModel.state.value.video.isPlaying)
        assertEquals(1, viewModel.state.value.index)

        viewModel.previous()
        awaitUntil("the third player was not created") { factory.createCount == 3 }
        advanceUntilIdle()
        assertTrue(factory.created[1].released)
        assertFalse(viewModel.state.value.video.isPlaying)
        assertEquals(0, viewModel.state.value.index)
    }

    @Test
    fun selectingAPhotoReleasesTheVideo() = runTest(main.testDispatcher) {
        val items = listOf(video(0), photo(1))
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory)
        viewModel.start(ViewerSource.photos(), items[0].uri, autoplayVideo = true)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val player = factory.latest!!

        viewModel.next()
        advanceUntilIdle()

        assertTrue(player.released)
        assertNull(viewModel.currentVideoPlayer.value)
        assertFalse(viewModel.state.value.video.isPlaying)
        assertEquals(MediaType.IMAGE, viewModel.state.value.item?.type)
    }

    @Test
    fun releaseVideoStopsAndClearsThePlayer() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri, autoplayVideo = true)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val player = factory.latest!!

        viewModel.releaseVideo()

        assertTrue(player.released)
        assertNull(viewModel.currentVideoPlayer.value)
        assertFalse(viewModel.state.value.video.isPlaying)
    }

    @Test
    fun aSlideshowStartsOnlyOnPhotos() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }

        viewModel.toggleSlideshow()

        assertFalse(viewModel.state.value.slideshow)
    }

    @Test
    fun aSlideshowSkipsVideosAndStopsOnTheLastPhoto() = runTest(main.testDispatcher) {
        val items = listOf(
            photo(0),
            video(1),
            photo(2),
            photo(3),
            video(4),
        )
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory, settings)
        viewModel.start(ViewerSource.photos(), items[0].uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleSlideshow()
        assertTrue(viewModel.state.value.slideshow)
        assertEquals(0, viewModel.state.value.index)

        advanceTicksUntil("the show did not skip the video") {
            viewModel.state.value.index == 2
        }
        assertTrue(viewModel.state.value.slideshow)
        assertEquals(0, factory.createCount)

        advanceTicksUntil("the show did not reach the last photo") {
            viewModel.state.value.index == 3
        }
        advanceTicksUntil("the show did not stop at the last photo") {
            !viewModel.state.value.slideshow
        }
        assertEquals(3, viewModel.state.value.index)
        assertTrue(viewModel.state.value.chromeVisible)
        assertEquals(0, factory.createCount)

        // The ticker is stopped; further time cannot move onto the trailing video.
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(3, viewModel.state.value.index)
    }

    @Test
    fun manualNextDuringAShowAlsoSkipsVideos() = runTest(main.testDispatcher) {
        val items = listOf(photo(0), video(1), photo(2))
        val settings = newSettings()
        settings.setSlideshowSeconds(10)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory, settings)
        viewModel.start(ViewerSource.photos(), items[0].uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleSlideshow()
        viewModel.next()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.slideshow)
        assertEquals(2, viewModel.state.value.index)
        assertEquals(0, factory.createCount)
        viewModel.toggleSlideshow()
    }

    @Test
    fun aShowPagesInMoreItemsUntilItFindsAPhoto() = runTest(main.testDispatcher) {
        val items = (0 until 260).map { index ->
            if (index in 200..207) video(index) else photo(index)
        }
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(items), factory, settings)
        viewModel.start(ViewerSource.photos(), items[199].uri)
        awaitUntil { !viewModel.state.value.loading }
        assertEquals(199, viewModel.state.value.index)

        viewModel.toggleSlideshow()
        advanceTicksUntil("the show did not page to the next photo") {
            viewModel.state.value.index == 208
        }

        assertTrue(viewModel.state.value.slideshow)
        assertEquals(MediaType.IMAGE, viewModel.state.value.item?.type)
        assertEquals(0, factory.createCount)
    }

    @Test
    fun aVideoPlayerErrorIsExposedInTheState() = runTest(main.testDispatcher) {
        val item = video(0)
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), factory)
        viewModel.start(ViewerSource.photos(), item.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }

        factory.latest!!.emitError()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.video.error)
    }

    @Test
    fun startingAgainReleasesThePreviousPlayer() = runTest(main.testDispatcher) {
        val first = video(0)
        val second = video(1)
        val repository = FakeMediaRepository(listOf(first, second))
        val factory = FakeVideoPlayerFactory()
        val viewModel = newViewModel(repository, factory)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { factory.latest != null && !viewModel.state.value.loading }
        val firstPlayer = factory.latest!!

        viewModel.start(ViewerSource.photos(), second.uri)
        awaitUntil("the second start did not build a player") { factory.createCount == 2 }

        assertTrue(firstPlayer.released)
        assertTrue(viewModel.state.value.loading || viewModel.state.value.item?.uri == second.uri)
    }

    @Test
    fun disposingWhileTheInitialLoadIsInFlightNeverCreatesOrPlaysAPlayer() =
        runTest(main.testDispatcher) {
            val item = video(0)
            val repository = GatedVideoRepository(FakeMediaRepository(listOf(item)))
            val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
            try {
                val factory = FakeVideoPlayerFactory()
                val viewModel = newViewModel(repository, factory, ioDispatcher = io)
                repository.blockPages()
                viewModel.start(ViewerSource.photos(), item.uri, autoplayVideo = true)
                awaitUntil("the initial page did not start") { repository.pageInFlight }

                viewModel.dispose()
                repository.release()
                awaitUntil("the blocked page did not finish") {
                    !repository.pageInFlight && viewModel.areJobsCompleted
                }
                advanceUntilIdle()

                assertEquals(0, factory.createCount)
                assertNull(viewModel.currentVideoPlayer.value)
                assertFalse(viewModel.state.value.video.playWhenReady)
            } finally {
                io.close()
            }
        }

    @Test
    fun disposingWhileAPageIsInFlightNeverPreparesTheNextVideo() = runTest(main.testDispatcher) {
        val items = (0 until 260).map { video(it) }
        val repository = GatedVideoRepository(FakeMediaRepository(items))
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try {
            val factory = FakeVideoPlayerFactory()
            val viewModel = newViewModel(repository, factory, ioDispatcher = io)
            viewModel.start(ViewerSource.photos(), items[199].uri, autoplayVideo = true)
            awaitUntil { factory.latest != null && !viewModel.state.value.loading }
            val existing = factory.latest!!
            val callsBeforeDispose = existing.calls.size

            repository.blockPages()
            viewModel.next()
            awaitUntil("the next page did not start") { repository.pageInFlight }

            viewModel.dispose()
            repository.release()
            awaitUntil("the blocked page did not finish") {
                !repository.pageInFlight && viewModel.areJobsCompleted
            }
            advanceUntilIdle()

            assertEquals(1, factory.createCount)
            assertTrue(existing.released)
            assertNull(viewModel.currentVideoPlayer.value)
            assertTrue(existing.calls.drop(callsBeforeDispose).none { it == "play" })
        } finally {
            io.close()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoModeScreenTest {
    @get:Rule
    val videoViewer = VideoViewerRobot()

    private val item = video(0, name = "Clip.mp4")
    private val fakePlayer = FakeVideoPlayer(durationMs = 65_000).also {
        // The screen is composed directly in these tests; give the fake the
        // prepared state a real setMedia would have produced.
        it.setMedia(item.uri)
    }
    private var state by mutableStateOf(
        ViewerUiState(
            item = item,
            index = 0,
            count = 3,
            zoom = ZoomRules.fit(),
            chromeVisible = true,
            slideshow = false,
            loading = false,
            video = fakePlayer.state.value,
        ),
    )
    private lateinit var controller: AppController

    private var toggleCalls = 0
    private var nextCalls = 0
    private var previousCalls = 0
    private var closeCalls = 0
    private val seeks = mutableListOf<Long>()

    private fun setScreen(initial: ViewerUiState = state) {
        state = initial
        controller = AppController(Navigator())
        videoViewer.showVideo(
            state = { state },
            callbacks = ViewerCallbacks(
                close = { closeCalls++ },
                next = { nextCalls++ },
                previous = { previousCalls++ },
                toggleZoom = {},
                pan = { _, _, _, _, _, _ -> },
                rotate = {
                    state = state.copy(
                        rotationQuarterTurns = (state.rotationQuarterTurns + 1) % 4,
                    )
                },
                toggleChrome = { state = state.copy(chromeVisible = !state.chromeVisible) },
                toggleSlideshow = {},
                toggleFavorite = {},
                onAnyKey = {},
                togglePlayPause = {
                    toggleCalls++
                    fakePlayer.toggle()
                    state = state.copy(video = fakePlayer.state.value)
                },
                seekBy = { delta ->
                    seeks += delta
                    fakePlayer.seekBy(delta)
                    state = state.copy(video = fakePlayer.state.value)
                },
                onShare = {},
                onDelete = {},
                onDetails = {},
            ),
            controller = controller,
        )
    }

    @Test
    fun okAndCallBothTogglePlayback() {
        setScreen()
        videoViewer.assertViewerFocused()
        videoViewer.assertVideoSurfaceDisplayed()
        videoViewer.assertPhotoAbsent()

        videoViewer.pressViewerKey(Key.DirectionCenter)
        assertEquals(1, toggleCalls)
        assertTrue(fakePlayer.state.value.isPlaying)

        assertTrue(videoViewer.handleHardwareKey(controller, HardwareKey.Call))
        assertEquals(2, toggleCalls)
        assertFalse(fakePlayer.state.value.isPlaying)
    }

    @Test
    fun leftAndRightSeekExactlyTenSeconds() {
        setScreen()

        videoViewer.pressViewerKey(Key.DirectionLeft)
        videoViewer.pressViewerKey(Key.DirectionRight)

        assertEquals(listOf(-10_000L, 10_000L), seeks)
        assertTrue(fakePlayer.calls.contains("seekBy:-10000"))
        assertTrue(fakePlayer.calls.contains("seekBy:10000"))
    }

    @Test
    fun upAndDownNavigateVideos() {
        setScreen()

        videoViewer.pressViewerKey(Key.DirectionUp)
        videoViewer.pressViewerKey(Key.DirectionDown)

        assertEquals(1, previousCalls)
        assertEquals(1, nextCalls)
    }

    @Test
    fun poundIsConsumedOnVideoAndRotatesNothing() {
        setScreen()

        assertTrue(videoViewer.handleHardwareKey(controller, HardwareKey.Pound))
        assertEquals(0, state.rotationQuarterTurns)

        // The preview key path has the same answer: consumed, no rotation.
        videoViewer.pressViewerKey(Key.Pound)
        assertEquals(0, state.rotationQuarterTurns)
    }

    @Test
    fun openingViewerActionsDoesNotReleaseTheVideoPlayer() {
        setScreen()

        videoViewer.updateOnIdle { assertTrue(videoViewer.handleHardwareKey(controller, HardwareKey.Star)) }
        videoViewer.assertViewerTextDisplayed("1 Favorite")
        videoViewer.assertTransportAbsent()
        assertFalse(fakePlayer.released)

        videoViewer.pressBack()

        videoViewer.assertViewerTextAbsent("1 Favorite")
        videoViewer.assertTransportDisplayed()
        assertFalse(fakePlayer.released)
    }

    @Test
    fun theTransportShowsPositionDurationAndContextualHints() {
        setScreen()

        videoViewer.assertTransportDisplayed()
        videoViewer.assertPositionDurationDisplayed("0:00 / 1:05")
        videoViewer.assertHintPresent("OK/Call")
        videoViewer.assertHintPresent("←→")
        videoViewer.assertHintPresent("↑↓")
        videoViewer.assertHintPresent("*")
        videoViewer.assertHintAbsent("Back")
        videoViewer.assertHintPresent("#")
        videoViewer.assertViewerTextDisplayed("Search")
        videoViewer.assertHintAbsent("Call")

        videoViewer.updateOnIdle {
            fakePlayer.setPosition(5_000)
            state = state.copy(video = fakePlayer.state.value)
        }
        videoViewer.settle()
        videoViewer.assertPositionDurationDisplayed("0:05 / 1:05")

        videoViewer.clickHint("OK/Call")
        assertEquals(1, toggleCalls)
        assertTrue(fakePlayer.state.value.isPlaying)

        videoViewer.clickHint("←→")
        assertEquals(listOf(10_000L), seeks)

        videoViewer.clickHint("↑↓")
        assertEquals(1, nextCalls)

        videoViewer.pressBack()
        assertEquals(1, closeCalls)
    }

    @Test
    fun aZeroDurationTransportStillShowsAnHonestPosition() {
        setScreen(
            state.copy(
                video = fakePlayer.state.value.copy(positionMs = 0, durationMs = 0),
            ),
        )

        videoViewer.assertTransportDisplayed()
        videoViewer.assertPositionDurationDisplayed("0:00 / 0:00")
    }

    @Test
    fun hiddenChromeCannotHideTheVideoTransport() {
        setScreen(state.copy(chromeVisible = false))

        videoViewer.assertTransportDisplayed()
        videoViewer.assertChromeDisplayed()
        videoViewer.assertHintPresent("OK/Call")
    }

    @Test
    fun bufferingAndEndedHintsFollowPlayIntent() {
        setScreen(
            state.copy(
                video = fakePlayer.state.value.copy(
                    ready = false,
                    playWhenReady = true,
                    isPlaying = false,
                ),
            ),
        )
        videoViewer.assertPlaybackLabelPresent("Pause")

        videoViewer.updateOnIdle {
            state = state.copy(
                video = state.video.copy(
                    ended = true,
                    playWhenReady = true,
                    isPlaying = false,
                ),
            )
        }
        videoViewer.settle()
        videoViewer.assertPlaybackLabelPresent("Play")
    }

    @Test
    fun aPlayerErrorShowsAnHonestMessageAndTheItemStaysNavigable() {
        setScreen(state.copy(video = fakePlayer.state.value.copy(error = true)))

        videoViewer.assertVideoErrorDisplayed()
        videoViewer.assertTransportDisplayed()

        videoViewer.pressViewerKey(Key.DirectionDown)
        assertEquals(1, nextCalls)
    }

    @Test
    fun theScreenStaysOnOnlyWhileTheVideoPlaysAndStopsOnDisposal() {
        setScreen(state.copy(video = fakePlayer.state.value.copy(isPlaying = true)))
        assertTrue(videoViewer.isKeepingScreenOn())

        videoViewer.updateOnIdle {
            state = state.copy(video = state.video.copy(isPlaying = false))
        }
        videoViewer.settle()
        assertFalse(videoViewer.isKeepingScreenOn())

        videoViewer.updateOnIdle {
            state = state.copy(video = state.video.copy(isPlaying = true))
        }
        videoViewer.settle()
        assertTrue(videoViewer.isKeepingScreenOn())

        videoViewer.removeViewer()
        assertFalse(videoViewer.isKeepingScreenOn())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoModeRouteTest {
    @get:Rule
    val videoViewer = VideoViewerRobot()

    @get:Rule
    val main = MainDispatcherRule()

    private class TestOwner : LifecycleOwner {
        override val lifecycle: LifecycleRegistry = LifecycleRegistry(this)
    }

    private val owner = TestOwner()

    @Test
    fun stoppingPausesAndDisposalReleasesThePlayer() {
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val item = video(0)
        val repository = FakeMediaRepository(listOf(item))
        val factory = FakeVideoPlayerFactory()
        val file = File(
            System.getProperty("java.io.tmpdir"),
            "video-mode-${UUID.randomUUID()}.preferences_pb",
        )
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        val viewModel = ViewerViewModel(
            repository = repository,
            favorites = FavoritesRepository(FakeFavoriteDao(), videoClock),
            settings = SettingsStore(dataStore),
            ioDispatcher = main.testDispatcher,
            videoPlayers = factory,
            deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
            messageStore = MessageStore(),
        )
        val controller = AppController(Navigator())
        videoViewer.showVideoRoute(
            screen = Screen.Viewer(
                uri = item.uri,
                source = ViewerSource.photos(),
                autoplayVideo = true,
            ),
            controller = controller,
            owner = owner,
            viewModel = viewModel,
        )

        videoViewer.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.currentVideoPlayer.value != null
        }
        val player = factory.latest!!
        assertTrue(player.state.value.playWhenReady)
        assertTrue(player.state.value.isPlaying)
        val pausesBeforeStop = player.calls.count { it == "pause" }

        videoViewer.updateOnIdle {
            // Lifecycle has no STOPPED state: CREATED is the state after ON_STOP.
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        videoViewer.settle()
        assertTrue(player.calls.count { it == "pause" } > pausesBeforeStop)
        assertEquals(0, player.releaseCount)

        videoViewer.removeVideoRoute()

        assertEquals(1, player.releaseCount)
        assertNull(viewModel.currentVideoPlayer.value)
    }
}

class VideoModeWiringTest {
    @Test
    fun gridCallPlaysVideosAndStartsPhotoSlideshows() {
        val clip = video(0)
        val still = photo(1)

        assertEquals(
            Screen.Viewer(still.uri, ViewerSource.photos(), startSlideshow = true),
            viewerForGridCall(still),
        )
        assertEquals(
            Screen.Viewer(clip.uri, ViewerSource.photos(), autoplayVideo = true),
            viewerForGridCall(clip),
        )
        assertEquals(
            Screen.Viewer(clip.uri, ViewerSource.favorites(), autoplayVideo = true),
            viewerForGridCall(clip, ViewerSource.favorites()),
        )
        assertEquals(
            Screen.Viewer(clip.uri, ViewerSource.album("camera"), autoplayVideo = true),
            viewerForGridCall(clip, ViewerSource.album("camera")),
        )
        assertEquals(
            Screen.Viewer(
                still.uri,
                ViewerSource.album("camera"),
                startSlideshow = true,
            ),
            viewerForGridCall(still, ViewerSource.album("camera")),
        )
    }
}

/** Blocks [page] on a real IO thread so disposal can race an in-flight read. */
private class GatedVideoRepository(
    private val delegate: FakeMediaRepository,
) : MediaRepository by delegate {
    private val gate = CountDownLatch(1)

    @Volatile
    private var gated = false

    @Volatile
    var pageInFlight = false
        private set

    fun blockPages() {
        gated = true
    }

    fun release() {
        gate.countDown()
    }

    override fun pageAfter(query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>> {
        if (gated) {
            pageInFlight = true
            try {
                gate.await(5, TimeUnit.SECONDS)
            } finally {
                pageInFlight = false
            }
        }
        return delegate.pageAfter(query, after, limit)
    }
}
