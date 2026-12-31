package com.crowleysimon.gallery.ui.screens.search

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.io.File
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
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
        settings: SettingsStore = newSettings(),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        ioDispatcher: CoroutineDispatcher = main.testDispatcher,
    ) = SearchViewModel(
        repository = repository,
        settings = settings,
        ioDispatcher = ioDispatcher,
        savedStateHandle = savedStateHandle,
    )

    private fun TestScope.awaitUntil(
        message: String = "search did not settle",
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

    @Test
    fun searchesAreCaseInsensitiveContainsMatches() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(
                galleryItem(0, name = "Beach.jpg"),
                galleryItem(1, name = "Sunset.jpg"),
                galleryItem(2, name = "BEACH-ball.png"),
            ),
        )
        val viewModel = newViewModel(repository)

        viewModel.onQueryChange("beach")
        awaitUntil { !viewModel.state.value.searching }

        assertEquals("beach", viewModel.state.value.query)
        assertEquals(
            listOf("Beach.jpg", "BEACH-ball.png"),
            viewModel.state.value.results.map { it.name },
        )
    }

    @Test
    fun theCurrentFilterIsAppliedAndTheResultCountIsBoundedAtTwoHundred() =
        runTest(main.testDispatcher) {
            val items = buildList {
                repeat(250) { index ->
                    add(galleryItem(index, name = "IMG_%04d.jpg".format(index)))
                }
                add(galleryItem(500, name = "IMG_clip.mp4", type = MediaType.VIDEO))
            }
            val repository = FakeMediaRepository(items)
            val settings = newSettings()
            settings.setFilter(MediaFilter.IMAGES)
            val viewModel = newViewModel(repository, settings)

            viewModel.onQueryChange("IMG")
            awaitUntil { !viewModel.state.value.searching }

            assertEquals(200, viewModel.state.value.results.size)
            assertTrue(viewModel.state.value.results.all { it.type == MediaType.IMAGE })
        }

    @Test
    fun aVideoFilterOnlyReturnsVideos() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(
                galleryItem(0, name = "Clip one.mp4", type = MediaType.VIDEO),
                galleryItem(1, name = "Clip two.jpg"),
            ),
        )
        val settings = newSettings()
        settings.setFilter(MediaFilter.VIDEOS)
        val viewModel = newViewModel(repository, settings)

        viewModel.onQueryChange("clip")
        awaitUntil { !viewModel.state.value.searching }

        assertEquals(listOf("Clip one.mp4"), viewModel.state.value.results.map { it.name })
    }

    @Test
    fun blankQueriesProduceNoResultsAndNoSearchingState() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(listOf(galleryItem(0, name = "Beach.jpg")))
        val viewModel = newViewModel(repository)

        viewModel.onQueryChange("   ")
        advanceUntilIdle()

        assertEquals("   ", viewModel.state.value.query)
        assertTrue(viewModel.state.value.results.isEmpty())
        assertFalse(viewModel.state.value.searching)
    }

    @Test
    fun changingTheQueryClearsStaleResultsWhileTheNewSearchRuns() =
        runTest(main.testDispatcher) {
            val repository = FakeMediaRepository(
                listOf(
                    galleryItem(0, name = "Beach.jpg"),
                    galleryItem(1, name = "Sunset.jpg"),
                ),
            )
            val viewModel = newViewModel(repository)
            viewModel.onQueryChange("beach")
            awaitUntil { viewModel.state.value.results.isNotEmpty() }

            viewModel.onQueryChange("sunset")

            assertTrue(viewModel.state.value.results.isEmpty())
            assertTrue(viewModel.state.value.searching)

            awaitUntil { !viewModel.state.value.searching }
            assertEquals(listOf("Sunset.jpg"), viewModel.state.value.results.map { it.name })
        }

    @Test
    fun aSavedQueryIsRestoredAndSearched() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(listOf(galleryItem(0, name = "Beach.jpg")))
        val handle = SavedStateHandle(mapOf(SearchViewModel.KEY_QUERY to "beach"))
        val viewModel = newViewModel(repository, savedStateHandle = handle)

        awaitUntil { viewModel.state.value.results.isNotEmpty() }

        assertEquals("beach", viewModel.state.value.query)
        assertEquals(listOf("Beach.jpg"), viewModel.state.value.results.map { it.name })
        assertFalse(viewModel.state.value.searching)
    }

    @Test
    fun unavailableDoesNotLookEmptyAndRetryLoadsResults() = runTest(main.testDispatcher) {
        val item = galleryItem(0, name = "Beach.jpg")
        val repository = FakeMediaRepository(listOf(item)).apply { unavailable = true }
        val viewModel = newViewModel(repository)

        viewModel.onQueryChange("beach")
        awaitUntil { viewModel.state.value.unavailable }
        assertTrue(viewModel.state.value.results.isEmpty())
        assertFalse(viewModel.state.value.searching)

        repository.unavailable = false
        viewModel.retry()
        awaitUntil { viewModel.state.value.results == listOf(item) }
        assertFalse(viewModel.state.value.unavailable)
    }

    @Test
    fun clearingRemovesTheQueryResultsAndSavedState() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(listOf(galleryItem(0, name = "Beach.jpg")))
        val handle = SavedStateHandle()
        val viewModel = newViewModel(repository, savedStateHandle = handle)
        viewModel.onQueryChange("beach")
        awaitUntil { viewModel.state.value.results.isNotEmpty() }

        viewModel.clear()

        assertEquals("", viewModel.state.value.query)
        assertTrue(viewModel.state.value.results.isEmpty())
        assertFalse(viewModel.state.value.searching)
        assertEquals(null, handle.get<String>(SearchViewModel.KEY_QUERY))
    }

    @Test
    fun aSlowEarlierSearchCannotOverwriteANewerQuery() = runTest(main.testDispatcher) {
        val delegate = FakeMediaRepository(
            listOf(
                galleryItem(0, name = "slow.jpg"),
                galleryItem(1, name = "fast.jpg"),
            ),
        )
        val repository = GatedSearchRepository(delegate)
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        try {
            val viewModel = newViewModel(repository, ioDispatcher = io)

            viewModel.onQueryChange("slow")
            awaitUntil("slow search never started") { repository.started }

            viewModel.onQueryChange("fast")
            advanceUntilIdle()
            repository.release()
            awaitUntil("newest query did not win") {
                !viewModel.state.value.searching &&
                    viewModel.state.value.results.singleOrNull()?.name == "fast.jpg"
            }

            assertEquals("fast", viewModel.state.value.query)
            assertEquals(listOf("fast.jpg"), viewModel.state.value.results.map { it.name })
        } finally {
            repository.release()
            io.close()
        }
    }
}

private class GatedSearchRepository(private val delegate: MediaRepository) :
    MediaRepository by delegate {
    private val gate = CountDownLatch(1)

    @Volatile
    var started: Boolean = false
        private set

    fun release() = gate.countDown()

    override fun searchResult(text: String, filter: MediaFilter, limit: Int): MediaResult<List<MediaItem>> {
        if (text == "slow") {
            started = true
            gate.await(5, TimeUnit.SECONDS)
        }
        return delegate.searchResult(text, filter, limit)
    }
}
