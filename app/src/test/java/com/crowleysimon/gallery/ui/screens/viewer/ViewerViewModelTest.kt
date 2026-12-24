package com.crowleysimon.gallery.ui.screens.viewer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.gallery.data.FavoriteEntity
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.domain.ZoomRules
import com.crowleysimon.gallery.testing.*
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    private fun newRepository(count: Int = 450) =
        FakeMediaRepository((0 until count).map { galleryItem(it) })

    private fun newSettings(): SettingsStore {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        return SettingsStore(dataStore)
    }

    private fun newViewModel(
        repository: MediaRepository,
        settings: SettingsStore = newSettings(),
        favorites: FavoritesRepository = FavoritesRepository(FakeFavoriteDao(), clock),
        ioDispatcher: CoroutineDispatcher = main.testDispatcher,
        videoPlayers: FakeVideoPlayerFactory = FakeVideoPlayerFactory(),
    ) = ViewerViewModel(
        repository = repository,
        favorites = favorites,
        settings = settings,
        ioDispatcher = ioDispatcher,
        videoPlayers = videoPlayers,
        deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
        messageStore = MessageStore(),
    )

    private fun TestScope.awaitUntil(
        message: String = "state did not settle",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            // Polling for readiness must not fire the slideshow's periodic ticker.
            runCurrent()
            if (predicate()) return
            Thread.sleep(5)
        }
        runCurrent()
        assertTrue(message, predicate())
    }

    /**
     * Advances the slideshow clock one interval at a time. Never call
     * `advanceUntilIdle` while the ticker runs: it would keep finding the next
     * delayed tick and never return.
     */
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
    fun restoredItemsBeyondTheOldLimitSupportPaginationAndMutation() = runTest(main.testDispatcher) {
        for (position in listOf(9_999, 10_000, 10_001)) {
            val repository = newRepository(count = 10_003)
            val target = repository.page(LibraryQuery(), position, 1).single()
            val viewModel = newViewModel(repository)
            viewModel.start(ViewerSource.photos(), target.uri)
            awaitUntil { !viewModel.state.value.loading }
            assertEquals("position $position", position, viewModel.state.value.index)
            assertEquals(target.uri, viewModel.state.value.item?.uri)
            viewModel.next()
            awaitUntil { viewModel.state.value.index == position + 1 }
            assertEquals(position + 1, viewModel.state.value.index)
            viewModel.previous()
            assertEquals(position, viewModel.state.value.index)

            repository.add(galleryItem(index = 20_000, name = "$position-mutated.jpg"))
            viewModel.start(ViewerSource.photos(), target.uri)
            awaitUntil { !viewModel.state.value.loading }
            assertEquals(target.uri, viewModel.state.value.item?.uri)
            assertFalse(viewModel.state.value.unavailable)
            viewModel.dispose()
        }
    }

    @Test
    fun startFindsTheRestoredUriByPagingAtIndex250Of450() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val expected = repository.page(LibraryQuery(), 250, 1).single()
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.photos(), expected.uri)
        awaitUntil { !viewModel.state.value.loading }

        val state = viewModel.state.value
        assertEquals(expected.uri, state.item?.uri)
        assertEquals(250, state.index)
        assertEquals(450, state.count)
        assertEquals(ZoomRules.fit(), state.zoom)
        assertTrue(state.chromeVisible)
        assertFalse(state.slideshow)
    }

    @Test
    fun photosAndAlbumsUseTheGridSortAndFilterReadAtStart() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 20)
        repository.add(galleryItem(index = 50, name = "clip.mp4", type = MediaType.VIDEO))
        val settings = newSettings()
        settings.setSort(SortOrder.OLDEST)
        settings.setFilter(MediaFilter.IMAGES)
        val expected = repository.page(
            LibraryQuery(sort = SortOrder.OLDEST, filter = MediaFilter.IMAGES),
            3,
            1,
        ).single()
        val viewModel = newViewModel(repository, settings)

        viewModel.start(ViewerSource.photos(), expected.uri)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(expected.uri, viewModel.state.value.item?.uri)
        assertEquals(3, viewModel.state.value.index)
        assertEquals(20, viewModel.state.value.count)
    }

    @Test
    fun albumSequencesAreScopedToTheirBucket() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            (0 until 10).map { index ->
                galleryItem(
                    index = index,
                    bucketId = if (index < 5) "camera" else "screenshots",
                    bucketName = if (index < 5) "Camera" else "Screenshots",
                )
            },
        )
        val expected = repository.page(LibraryQuery(bucketId = "camera"), 2, 1).single()
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.album("camera"), expected.uri)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(expected.uri, viewModel.state.value.item?.uri)
        assertEquals(2, viewModel.state.value.index)
        assertEquals(5, viewModel.state.value.count)
    }

    @Test
    fun nextAtTheLoadedEdgePagesInWithoutDuplicates() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val start = repository.page(LibraryQuery(), 190, 1).single()
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.photos(), start.uri)
        awaitUntil { !viewModel.state.value.loading }
        assertEquals(190, viewModel.state.value.index)

        val seen = mutableListOf(viewModel.state.value.item!!.uri)
        for (expectedIndex in 191..210) {
            viewModel.next()
            awaitUntil("did not reach $expectedIndex") {
                viewModel.state.value.index == expectedIndex
            }
            seen += viewModel.state.value.item!!.uri
        }

        assertEquals(21, seen.size)
        assertEquals(21, seen.distinct().size)
        assertEquals(450, viewModel.state.value.count)
    }

    @Test
    fun aPageCompletingAfterGoingBackDoesNotJumpForward() = runTest(main.testDispatcher) {
        val delegate = newRepository()
        val repository = GatedRepository(delegate)
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try {
            val viewModel = newViewModel(repository, ioDispatcher = io)
            val item199 = delegate.page(LibraryQuery(), 199, 1).single()
            viewModel.start(ViewerSource.photos(), item199.uri)
            awaitUntil { !viewModel.state.value.loading }
            assertEquals(199, viewModel.state.value.index)

            repository.blockPages()
            viewModel.next()
            awaitUntil("the next page did not start") { repository.pageInFlight }
            viewModel.previous()
            assertEquals(198, viewModel.state.value.index)

            repository.release()
            awaitUntil("the next page did not finish") {
                !repository.pageInFlight && !viewModel.isPaging
            }

            assertEquals(198, viewModel.state.value.index)
            assertEquals(
                delegate.page(LibraryQuery(), 198, 1).single().uri,
                viewModel.state.value.item?.uri,
            )

            // The page is retained: stepping forward crosses the old page edge
            // without another repository read.
            viewModel.next()
            advanceUntilIdle()
            assertEquals(199, viewModel.state.value.index)
            viewModel.next()
            advanceUntilIdle()
            assertEquals(200, viewModel.state.value.index)
        } finally {
            io.close()
        }
    }

    @Test
    fun previousAtZeroAndNextAtTheLastItemClamp() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository)
        val first = repository.page(LibraryQuery(), 0, 1).single()

        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }
        viewModel.previous()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.index)
        assertEquals(first.uri, viewModel.state.value.item?.uri)

        val last = repository.page(LibraryQuery(), 449, 1).single()
        viewModel.start(ViewerSource.photos(), last.uri)
        awaitUntil { !viewModel.state.value.loading }
        assertEquals(449, viewModel.state.value.index)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(449, viewModel.state.value.index)
        assertEquals(last.uri, viewModel.state.value.item?.uri)
    }

    @Test
    fun favoritesKeepAddedAtOrderAndLoadBoundedPages() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 10)
        val item1 = repository.page(LibraryQuery(), 1, 1).single()
        val item5 = repository.page(LibraryQuery(), 5, 1).single()
        val item8 = repository.page(LibraryQuery(), 8, 1).single()
        val dao = FakeFavoriteDao(
            listOf(
                FavoriteEntity(item1.uri, 300),
                FavoriteEntity(item5.uri, 200),
                FavoriteEntity(item8.uri, 100),
            ),
        )
        val viewModel = newViewModel(
            repository,
            favorites = FavoritesRepository(dao, clock),
        )

        viewModel.start(ViewerSource.favorites(), item5.uri)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(item5.uri, viewModel.state.value.item?.uri)
        assertEquals(1, viewModel.state.value.index)
        assertEquals(3, viewModel.state.value.count)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(item8.uri, viewModel.state.value.item?.uri)
        assertEquals(2, viewModel.state.value.index)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(2, viewModel.state.value.index)

        viewModel.previous()
        advanceUntilIdle()
        assertEquals(item5.uri, viewModel.state.value.item?.uri)
    }

    @Test
    fun searchUsesTheCurrentFilterAndNeverPages() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            (0 until 5).map { galleryItem(it, name = "IMG_%04d.jpg".format(it)) },
        )
        repository.add(
            galleryItem(
                index = 10,
                name = "IMG_movie.mp4",
                type = MediaType.VIDEO,
                durationMs = 5_000,
            ),
        )
        val settings = newSettings()
        settings.setFilter(MediaFilter.IMAGES)
        val results = repository.search("IMG", MediaFilter.IMAGES, 200)
        val start = results[2]
        val viewModel = newViewModel(repository, settings)

        viewModel.start(ViewerSource.search("IMG"), start.uri)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(start.uri, viewModel.state.value.item?.uri)
        assertEquals(2, viewModel.state.value.index)
        assertEquals(5, viewModel.state.value.count)

        repeat(5) {
            viewModel.next()
            advanceUntilIdle()
        }
        assertEquals(4, viewModel.state.value.index)
        assertEquals(5, viewModel.state.value.count)
    }

    @Test
    fun zoomRotationAndPanFollowThePureRules() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 5)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleZoom()
        assertEquals(2f, viewModel.state.value.zoom.scale, 0f)
        viewModel.toggleZoom()
        assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)

        viewModel.toggleZoom()
        viewModel.pan(
            dx = -10_000f,
            dy = 0f,
            viewportWidth = 480f,
            viewportHeight = 640f,
            imageWidth = 480f,
            imageHeight = 640f,
        )
        assertEquals(-240f, viewModel.state.value.zoom.offsetX, 0f)
        viewModel.pan(
            dx = 0f,
            dy = -10_000f,
            viewportWidth = 480f,
            viewportHeight = 640f,
            imageWidth = 480f,
            imageHeight = 640f,
        )
        assertEquals(-320f, viewModel.state.value.zoom.offsetY, 0f)

        viewModel.rotate()
        assertEquals(1, viewModel.state.value.rotationQuarterTurns)
        assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)
        repeat(3) { viewModel.rotate() }
        assertEquals(0, viewModel.state.value.rotationQuarterTurns)
    }

    @Test
    fun rotationResetsWhenAdvancingToAnotherItem() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 5)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.rotate()
        assertEquals(1, viewModel.state.value.rotationQuarterTurns)

        viewModel.next()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.rotationQuarterTurns)
    }

    @Test
    fun panAtFitIsANoOp() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 5)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.pan(100f, 100f, 480f, 640f, 480f, 640f)

        assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)
    }

    @Test
    fun anExternallyDeletedCurrentItemClearsSoTheRouteCloses() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 5)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }
        assertEquals(first.uri, viewModel.state.value.item?.uri)

        // Another app deletes the row and MediaStore notifies.
        repository.remove(first.uri)
        repository.emitChange()
        awaitUntil { viewModel.state.value.item == null }

        assertFalse(viewModel.state.value.loading)
        assertEquals(0, viewModel.state.value.count)
    }

    @Test
    fun deleteAdvancesToTheNextItemAndResetsZoom() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 10)
        val item3 = repository.page(LibraryQuery(), 3, 1).single()
        val item4 = repository.page(LibraryQuery(), 4, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), item3.uri)
        awaitUntil { !viewModel.state.value.loading }
        viewModel.toggleZoom()

        viewModel.submitDeleteResult(listOf(item3.uri))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(item4.uri, state.item?.uri)
        assertEquals(3, state.index)
        assertEquals(9, state.count)
        assertEquals(ZoomRules.fit(), state.zoom)
    }

    @Test
    fun deletingTheLastItemFallsBackToThePrevious() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 10)
        val last = repository.page(LibraryQuery(), 9, 1).single()
        val previous = repository.page(LibraryQuery(), 8, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), last.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.submitDeleteResult(listOf(last.uri))
        advanceUntilIdle()

        assertEquals(previous.uri, viewModel.state.value.item?.uri)
        assertEquals(8, viewModel.state.value.index)
        assertEquals(9, viewModel.state.value.count)
    }

    @Test
    fun deletingTheLastLoadedItemPagesInTheNextOne() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val item199 = repository.page(LibraryQuery(), 199, 1).single()
        val item200 = repository.page(LibraryQuery(), 200, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), item199.uri)
        awaitUntil { !viewModel.state.value.loading }
        assertEquals(199, viewModel.state.value.index)

        repository.remove(item199.uri)
        viewModel.submitDeleteResult(listOf(item199.uri))
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(item200.uri, viewModel.state.value.item?.uri)
        assertEquals(199, viewModel.state.value.index)
        assertEquals(449, viewModel.state.value.count)
        assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)
    }

    @Test
    fun deletingTheOnlyItemFinishesWithNoItem() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 1)
        val only = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository)
        viewModel.start(ViewerSource.photos(), only.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.submitDeleteResult(listOf(only.uri))
        advanceUntilIdle()

        assertNull(viewModel.state.value.item)
        assertEquals(0, viewModel.state.value.count)
        assertFalse(viewModel.state.value.loading)
    }

    @Test
    fun slideshowAdvancesHidesChromeAndStopsAtTheEnd() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 3)
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository, settings)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleSlideshow()
        assertTrue(viewModel.state.value.slideshow)
        assertFalse(viewModel.state.value.chromeVisible)

        advanceTicksUntil("slideshow did not reach the second item") {
            viewModel.state.value.index == 1
        }
        assertTrue(viewModel.state.value.slideshow)
        assertFalse(viewModel.state.value.chromeVisible)

        advanceTicksUntil("slideshow did not reach the last item") {
            viewModel.state.value.index == 2
        }
        assertTrue(viewModel.state.value.slideshow)

        advanceTicksUntil("slideshow did not stop at the end") {
            !viewModel.state.value.slideshow
        }
        assertTrue(viewModel.state.value.chromeVisible)
        assertEquals(2, viewModel.state.value.index)

        // The ticker is stopped: more virtual time cannot move the item.
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(2, viewModel.state.value.index)
    }

    @Test
    fun anyKeyStopsTheSlideshowBeforeTheNextAction() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 3)
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository, settings)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }
        viewModel.toggleSlideshow()
        advanceTicksUntil { viewModel.state.value.index == 1 }

        viewModel.onAnyKey()

        assertFalse(viewModel.state.value.slideshow)
        assertTrue(viewModel.state.value.chromeVisible)
        assertEquals(1, viewModel.state.value.index)

        // The normal viewer action still runs after the stop.
        viewModel.toggleZoom()
        assertEquals(2f, viewModel.state.value.zoom.scale, 0f)

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(1, viewModel.state.value.index)
    }

    @Test
    fun callTogglesTheSlideshowOnly() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 3)
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository, settings)
        viewModel.start(ViewerSource.photos(), first.uri)
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleSlideshow()
        assertTrue(viewModel.state.value.slideshow)
        viewModel.toggleSlideshow()
        assertFalse(viewModel.state.value.slideshow)
        assertTrue(viewModel.state.value.chromeVisible)
    }

    @Test
    fun startSlideshowBeginsAfterAPhotoLoadsAndHidesTheChrome() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 3)
        val settings = newSettings()
        settings.setSlideshowSeconds(1)
        val first = repository.page(LibraryQuery(), 0, 1).single()
        val viewModel = newViewModel(repository, settings)

        viewModel.start(ViewerSource.photos(), first.uri, startSlideshow = true)
        // The flag must never start a show before the initial item is applied.
        assertFalse(viewModel.state.value.slideshow)

        awaitUntil { !viewModel.state.value.loading }
        assertTrue(viewModel.state.value.slideshow)
        assertFalse(viewModel.state.value.chromeVisible)

        advanceTicksUntil("slideshow did not advance after a flagged launch") {
            viewModel.state.value.index == 1
        }
        assertTrue(viewModel.state.value.slideshow)
    }

    @Test
fun startSlideshowIsIgnoredForAVideo() = runTest(main.testDispatcher) {
        val video = galleryItem(0, name = "Clip.mp4", type = MediaType.VIDEO)
        val repository = FakeMediaRepository(listOf(video))
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.photos(), video.uri, startSlideshow = true)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(video.uri, viewModel.state.value.item?.uri)
        assertFalse(viewModel.state.value.slideshow)
        assertTrue(viewModel.state.value.chromeVisible)
    }

    @Test
    fun favoritesPagingAdvancesByInputsWhenRowsAreMissing() = runTest(main.testDispatcher) {
        val items = (0 until 201).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val entities = buildList {
            add(FavoriteEntity("content://media/external/images/media/9999", 100))
            addAll(items.map { FavoriteEntity(it.uri, 99) })
        }
        val viewModel = newViewModel(
            repository,
            favorites = FavoritesRepository(FakeFavoriteDao(entities), clock),
        )
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }
        assertEquals(199, viewModel.state.value.index)

        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }
        assertEquals(200, viewModel.state.value.index)
        assertEquals(listOf(200, 2), repository.batchRequests.map { it.size })
        viewModel.dispose()
    }

    @Test
    fun favoritesAtLoadedBoundaryActuallyFetchNextBatch() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val viewModel = newViewModel(
            repository,
            favorites = FavoritesRepository(
                FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) }), clock,
            ),
        )
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }
        assertEquals(225, viewModel.state.value.count)

        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }

        assertEquals(200, viewModel.state.value.index)
        assertEquals(225, viewModel.state.value.count)
        assertEquals(2, repository.batchRequests.size)
        assertEquals(25, repository.batchRequests.last().size)
        assertEquals(items.drop(200).map { it.uri }, repository.batchRequests.last())
    }

    @Test
    fun favoriteEmissionsDoNotMoveTheNextPageInputSnapshot() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val dao = FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) })
        val favorites = FavoritesRepository(dao, clock)
        val viewModel = newViewModel(repository, favorites = favorites)
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }

        favorites.toggle(items[199].uri)
        awaitUntil { !viewModel.state.value.isFavorite }
        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }

        assertEquals(items[200].uri, viewModel.state.value.item?.uri)
        assertEquals(200, viewModel.state.value.index)
        // Unfavoriting does not remove the media row. The generation's raw
        // input snapshot still resolves all 225 items without re-reading Room.
        assertEquals(225, viewModel.state.value.count)
        assertEquals(items.drop(200).map { it.uri }, repository.batchRequests.last())
    }

    @Test
    fun favoriteEmissionsDoNotMoveTheDeletionPageInputSnapshot() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val dao = FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) })
        val favorites = FavoritesRepository(dao, clock)
        val viewModel = newViewModel(repository, favorites = favorites)
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }

        favorites.toggle(items[199].uri)
        awaitUntil { !viewModel.state.value.isFavorite }
        viewModel.submitDeleteResult(listOf(items[199].uri))
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }

        assertEquals(items[200].uri, viewModel.state.value.item?.uri)
        assertEquals(199, viewModel.state.value.index)
        assertEquals(224, viewModel.state.value.count)
        assertEquals(items.drop(200).map { it.uri }, repository.batchRequests.last())
    }

    @Test
    fun favoritesSlideshowCrossesLoadedBoundaryFetchesAndKeepsRunning() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val settings = newSettings().apply { setSlideshowSeconds(1) }
        val viewModel = newViewModel(
            repository,
            settings = settings,
            favorites = FavoritesRepository(
                FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) }), clock,
            ),
        )
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }
        viewModel.toggleSlideshow()

        advanceTicksUntil("slideshow was stranded at the loaded Favorites boundary") {
            viewModel.state.value.index == 200
        }

        assertEquals(items[200].uri, viewModel.state.value.item?.uri)
        assertTrue(viewModel.state.value.slideshow)
        assertEquals(25, repository.batchRequests.last().size)
        viewModel.stopSlideshow()
    }

    @Test
    fun deletingLastLoadedFavoritePagesInsteadOfRetainingItsAnchor() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val viewModel = newViewModel(
            repository,
            favorites = FavoritesRepository(
                FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) }), clock,
            ),
        )
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }

        viewModel.submitDeleteResult(listOf(items[199].uri))
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }

        assertEquals(199, viewModel.state.value.index)
        assertEquals(224, viewModel.state.value.count)
        assertFalse(viewModel.state.value.loading)
        assertEquals(25, repository.batchRequests.last().size)
    }

    @Test
    fun favoriteBatchFailureRetainsAnchorAndDoesNotTurnEmpty() = runTest(main.testDispatcher) {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        repository.unavailableUris = items.drop(200).mapTo(mutableSetOf()) { it.uri }
        val viewModel = newViewModel(
            repository,
            favorites = FavoritesRepository(
                FakeFavoriteDao(items.map { FavoriteEntity(it.uri, 1_000L - it.id) }), clock,
            ),
        )
        viewModel.start(ViewerSource.favorites(), items[199].uri)
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }
        val previous = viewModel.state.value.item

        viewModel.next()
        awaitUntil { viewModel.state.value.unavailable }

        assertEquals(previous, viewModel.state.value.item)
        assertEquals(199, viewModel.state.value.index)
        assertEquals(225, viewModel.state.value.count)
        assertFalse(viewModel.state.value.loading)
        repository.unavailableUris = emptySet()
        viewModel.retry()
        awaitUntil { viewModel.state.value.item?.uri == items[199].uri }
        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == items[200].uri }
    }

    private fun danglingFavorites() = FavoritesRepository(
        FakeFavoriteDao(
            (0..400).map { index -> FavoriteEntity(galleryItem(index).uri, 1_000L - index) },
        ),
        clock,
    )

    private fun repositoryWithAnUnresolvedMiddleFavoritePage() = FakeMediaRepository(
        (0 until 200).map { galleryItem(it) } + galleryItem(400),
    )

    @Test
    fun emptyIntermediateFavoriteBatchDoesNotStrandNext() = runTest(main.testDispatcher) {
        val items = (0 until 200).map { galleryItem(it) }
        val target = galleryItem(400)
        val repository = repositoryWithAnUnresolvedMiddleFavoritePage()
        val viewModel = newViewModel(repository, favorites = danglingFavorites())
        viewModel.start(ViewerSource.favorites(), items.last().uri)
        awaitUntil { viewModel.state.value.item?.uri == items.last().uri }

        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == target.uri }

        assertEquals(200, viewModel.state.value.index)
        assertEquals(201, viewModel.state.value.count)
        assertFalse(viewModel.state.value.unavailable)
        assertEquals(3, repository.batchRequests.size)
        assertEquals(200, repository.batchRequests[1].size)
        assertEquals(1, repository.batchRequests.last().size)
    }

    @Test
    fun slideshowSkipsAnEmptyIntermediateFavoriteBatch() = runTest(main.testDispatcher) {
        val items = (0 until 200).map { galleryItem(it) }
        val target = galleryItem(400)
        val viewModel = newViewModel(
            repositoryWithAnUnresolvedMiddleFavoritePage(),
            favorites = danglingFavorites(),
        )
        viewModel.start(ViewerSource.favorites(), items.last().uri)
        awaitUntil { viewModel.state.value.item?.uri == items.last().uri }
        viewModel.toggleSlideshow()

        advanceTicksUntil("slideshow stopped at a merely unresolved batch") {
            viewModel.state.value.item?.uri == target.uri
        }
        assertEquals(200, viewModel.state.value.index)
        assertEquals(201, viewModel.state.value.count)
        assertTrue(viewModel.state.value.slideshow)
        advanceTicksUntil("slideshow did not stop at the resolved end of Favorites") {
            !viewModel.state.value.slideshow
        }
        assertFalse(viewModel.state.value.slideshow)
        assertEquals(target.uri, viewModel.state.value.item?.uri)
        assertFalse(viewModel.state.value.unavailable)
    }

    @Test
    fun deletingFavoriteBeforeConfirmedMissingBatchCannotCoerceAnEmptyRange() =
        runTest(main.testDispatcher) {
            val only = galleryItem(0)
            val viewModel = newViewModel(
                FakeMediaRepository(listOf(only)),
                favorites = danglingFavorites(),
            )
            viewModel.start(ViewerSource.favorites(), only.uri)
            awaitUntil { viewModel.state.value.item?.uri == only.uri }

            viewModel.submitDeleteResult(listOf(only.uri))
            awaitUntil { viewModel.state.value.item == null && !viewModel.state.value.loading }

            assertEquals(0, viewModel.state.value.index)
            assertEquals(0, viewModel.state.value.count)
            assertFalse(viewModel.state.value.unavailable)
        }

    @Test
    fun deletingTheLastResolvedFavoriteStillConsumesTheUnresolvedTailToAValidItem() =
        runTest(main.testDispatcher) {
            val items = (0 until 200).map { galleryItem(it) }
            val target = galleryItem(400)
            val repository = repositoryWithAnUnresolvedMiddleFavoritePage()
            val viewModel = newViewModel(repository, favorites = danglingFavorites())
            viewModel.start(ViewerSource.favorites(), items.last().uri)
            awaitUntil { viewModel.state.value.item?.uri == items.last().uri }

            viewModel.submitDeleteResult(listOf(items.last().uri))
            awaitUntil { viewModel.state.value.item?.uri == target.uri }

            assertEquals(target.uri, viewModel.state.value.item?.uri)
            assertEquals(199, viewModel.state.value.index)
            assertEquals(200, viewModel.state.value.count)
            assertFalse(viewModel.state.value.loading)
            assertFalse(viewModel.state.value.unavailable)
            assertEquals(3, repository.batchRequests.size)
            assertEquals(listOf(target.uri), repository.batchRequests.last())
        }

    @Test
    fun anAbsentStartUriFinishesLoadingWithNoItem() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 5)
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.photos(), "content://media/external/images/media/999")

        awaitUntil { !viewModel.state.value.loading }
        assertNull(viewModel.state.value.item)
        assertFalse(viewModel.state.value.loading)
        assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)
    }

    @Test
    fun emptyStartUriFallsBackToTheFirstItemInAnAlbum() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            (0 until 3).map { index ->
                galleryItem(index = index, bucketId = "camera", bucketName = "Camera")
            },
        )
        val first = repository.page(LibraryQuery(bucketId = "camera"), 0, 1).single()
        val viewModel = newViewModel(repository)

        viewModel.start(ViewerSource.album("camera"), "")
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(first.uri, viewModel.state.value.item?.uri)
        assertEquals(0, viewModel.state.value.index)
        assertEquals(3, viewModel.state.value.count)
    }

    @Test
    fun favoriteStateFollowsTheRepositoryAndTogglesForTheCurrentItem() = runTest(main.testDispatcher) {
        val repository = newRepository(count = 3)
        val item0 = repository.page(LibraryQuery(), 0, 1).single()
        val item1 = repository.page(LibraryQuery(), 1, 1).single()
        val dao = FakeFavoriteDao(listOf(FavoriteEntity(item0.uri, 10)))
        val favorites = FavoritesRepository(dao, clock)
        val viewModel = newViewModel(repository, favorites = favorites)

        viewModel.start(ViewerSource.photos(), item0.uri)
        awaitUntil { !viewModel.state.value.loading && viewModel.state.value.isFavorite }

        viewModel.toggleFavorite()
        awaitUntil { !viewModel.state.value.isFavorite }
        assertFalse(favorites.isFavorite(item0.uri))

        viewModel.toggleFavorite()
        awaitUntil { viewModel.state.value.isFavorite }
        assertTrue(favorites.isFavorite(item0.uri))

        viewModel.next()
        awaitUntil { viewModel.state.value.item?.uri == item1.uri }
        awaitUntil("favorite did not follow the new item") { !viewModel.state.value.isFavorite }
    }

    @Test
    fun externalUriNotInMediaStoreLoadsSupportsZoomRotateAndSurvivesLibraryChanges() =
        runTest(main.testDispatcher) {
            val repository = newRepository(count = 2)
            val viewModel = newViewModel(repository)
            val uri = "content://com.crowleysimon.files.fileprovider/files/receipt.png"

            viewModel.start(
                source = ViewerSource.external(
                    type = MediaType.IMAGE,
                    mimeType = "image/png",
                    displayName = "receipt.png",
                ),
                startUri = uri,
            )
            awaitUntil { !viewModel.state.value.loading }

            val loaded = viewModel.state.value
            assertTrue(loaded.isExternal)
            assertEquals(1, loaded.count)
            assertEquals(uri, loaded.item?.uri)
            assertEquals(MediaType.IMAGE, loaded.item?.type)
            assertEquals("receipt.png", loaded.item?.name)
            assertEquals("image/png", loaded.item?.mimeType)

            viewModel.toggleZoom()
            assertTrue(viewModel.state.value.zoom.scale > 1f)

            viewModel.rotate()
            assertEquals(1, viewModel.state.value.rotationQuarterTurns)
            assertEquals(ZoomRules.fit(), viewModel.state.value.zoom)

            // Slideshow is suppressed for a single external item.
            viewModel.toggleSlideshow()
            assertFalse(viewModel.state.value.slideshow)

            // MediaStore change notifications must not dismiss an external URI.
            repository.emitChange()
            advanceUntilIdle()
            assertEquals(uri, viewModel.state.value.item?.uri)
        }
}

/**
 * Blocks the next [page] call on a real IO thread so a test can move the viewer
 * while a page is in flight.
 */
private class GatedRepository(private val delegate: FakeMediaRepository) :
    MediaRepository by delegate {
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
