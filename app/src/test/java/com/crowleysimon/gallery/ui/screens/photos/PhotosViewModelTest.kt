package com.crowleysimon.gallery.ui.screens.photos

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.DateGroupLabel
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.*
import com.crowleysimon.gallery.testing.FIXED_LIBRARY_TIMELINE
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PhotosViewModelTest {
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
        repository: FakeMediaRepository,
        settings: SettingsStore,
        accessStore: AccessStateStore = AccessStateStore(),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        selectionController: SelectionController = SelectionController(),
        favorites: FavoritesRepository = FavoritesRepository(FakeFavoriteDao(), clock),
        ioDispatcher: CoroutineDispatcher = main.testDispatcher,
    ) = PhotosViewModel(
        repository = repository,
        settings = settings,
        accessStore = accessStore,
        clock = clock,
        ioDispatcher = ioDispatcher,
        deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
        messageStore = MessageStore(),
        selectionController = selectionController,
        favorites = favorites,
        savedStateHandle = savedStateHandle,
    )

    private suspend fun TestScope.awaitUntil(
        message: String = "state did not settle",
        predicate: suspend () -> Boolean,
    ) {
        val deadline = System.nanoTime() + 3_000_000_000
        while (System.nanoTime() < deadline) {
            advanceUntilIdle()
            if (predicate()) return
            // DataStore delivers on real IO. Suspend and let runTest wait for
            // that work rather than black-box sleeping on the test thread.
            withContext(Dispatchers.IO) { delay(5) }
        }
        advanceUntilIdle()
        assertTrue(message, predicate())
    }

    private fun PhotosUiState.loadedItems() = groups.flatMap { it.items }

    @Test
    fun firstLoadPagesTwoHundredNewestFirstGroupedByDate() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())

        awaitUntil { !viewModel.state.value.loading && viewModel.state.value.groups.isNotEmpty() }

        val state = viewModel.state.value
        val items = state.loadedItems()
        assertEquals(450, state.total)
        assertEquals(200, items.size)
        assertEquals(3, state.columns)
        assertEquals(200, items.map { it.uri }.distinct().size)
        assertEquals(
            items.map { it.timelineAtEpochSec }.sortedDescending(),
            items.map { it.timelineAtEpochSec },
        )
        assertEquals(DateGroupLabel.Today, state.groups.first().title)
        assertEquals(items.first().uri, state.focusUri)
    }

    @Test
    fun loadMoreAppendsToTheFullLibraryWithoutDuplicateKeys() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { !viewModel.state.value.loading && viewModel.state.value.groups.isNotEmpty() }

        repeat(4) {
            viewModel.loadMore()
            advanceUntilIdle()
        }
        awaitUntil { viewModel.state.value.loadedItems().size == 450 }

        val items = viewModel.state.value.loadedItems()
        assertEquals(450, items.size)
        assertEquals(450, items.map { it.uri }.distinct().size)
        assertEquals(450, viewModel.state.value.total)
        assertFalse(viewModel.state.value.loading)
        assertFalse(viewModel.state.value.loadingMore)
    }

    @Test
    fun repositoryChangeRefreshesAndKeepsTheNearestItemFocused() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        val before = viewModel.state.value.loadedItems()
        val focused = before[10]
        val expected = before[11]
        viewModel.focus(focused.uri)

        repository.remove(focused.uri)
        repository.emitChange()
        awaitUntil { viewModel.state.value.focusUri == expected.uri }

        val after = viewModel.state.value.loadedItems()
        assertFalse(after.any { it.uri == focused.uri })
        assertEquals(449, viewModel.state.value.total)
        assertEquals(expected.uri, viewModel.state.value.focusUri)
    }

    @Test
    fun keepingTheFocusedItemOnRefreshKeepsItsUri() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        val focused = viewModel.state.value.loadedItems()[25]
        viewModel.focus(focused.uri)

        repository.add(galleryItem(10_000))
        repository.emitChange()
        awaitUntil { viewModel.state.value.total == 451 }

        assertEquals(focused.uri, viewModel.state.value.focusUri)
    }

    @Test
    fun nameSortIsOneUnlabelledGroup() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val viewModel = newViewModel(newRepository(), settings)
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        settings.setSort(SortOrder.NAME)
        awaitUntil { viewModel.state.value.groups.size == 1 }

        val group = viewModel.state.value.groups.single()
        assertEquals(null, group.title)
        assertEquals("IMG_0000.jpg", group.items.first().name)
        assertEquals(group.items.map { it.name.lowercase() }.sorted(), group.items.map { it.name.lowercase() })
    }

    @Test
    fun favoriteUrisFollowTheFavoritesFlowWithoutAReload() = runTest(main.testDispatcher) {
        val repository = newRepository(3)
        val favorites = FavoritesRepository(FakeFavoriteDao(), clock)
        val viewModel = newViewModel(repository, newSettings(), favorites = favorites)
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        val item = repository.all().first()
        favorites.toggle(item.uri)
        awaitUntil { item.uri in viewModel.state.value.favoriteUris }

        favorites.toggle(item.uri)
        awaitUntil { viewModel.state.value.favoriteUris.isEmpty() }
        assertEquals(3, viewModel.state.value.total)
    }

    @Test
    fun partialAccessTracksTheAccessStore() = runTest(main.testDispatcher) {
        val accessStore = AccessStateStore()
        val viewModel = newViewModel(newRepository(), newSettings(), accessStore)
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }
        assertFalse(viewModel.state.value.partialAccess)

        accessStore.update(AccessState.Partial)
        awaitUntil { viewModel.state.value.partialAccess }

        accessStore.update(AccessState.Full)
        awaitUntil { !viewModel.state.value.partialAccess }
    }

    @Test
    fun gridColumnsFollowSettings() = runTest(main.testDispatcher) {
        val settings = newSettings()
        val viewModel = newViewModel(newRepository(), settings)
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        settings.setGridColumns(2)
        awaitUntil { viewModel.state.value.columns == 2 }
    }

    @Test
    fun lateUnfilteredLoadCannotOverwriteTheVideosFilter() = runTest(main.testDispatcher) {
        val repository = newRepository()
        repository.add(galleryItem(900, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000L))
        repository.blockAllCount = true
        val settings = newSettings()
        // Read the initial setting before launching the deliberately stale load.
        awaitUntil { settings.filter.first() == MediaFilter.ALL }
        val viewModel = newViewModel(repository, settings, ioDispatcher = Dispatchers.IO)
        try {
            val initialCount = async(Dispatchers.IO) {
                repository.allCountRequests.receive()
            }
            awaitUntil { initialCount.isCompleted }
            settings.setFilter(MediaFilter.VIDEOS)
            repository.allowAllCount.countDown()
            awaitUntil {
                viewModel.state.value.total == 1 &&
                    viewModel.state.value.loadedItems().singleOrNull()?.type == MediaType.VIDEO
            }
            val video = viewModel.state.value.loadedItems().single()
            assertEquals(65_000L, video.durationMs)
        } finally {
            repository.allowAllCount.countDown()
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun filteringRefreshesTheCountAndTheItems() = runTest(main.testDispatcher) {
        val repository = newRepository()
        repository.add(
            galleryItem(
                index = 900,
                name = "clip.mp4",
                type = MediaType.VIDEO,
                durationMs = 65_000,
                timelineAtEpochSec = 1_792_490_100L,
            ),
        )
        val settings = newSettings()
        val viewModel = newViewModel(repository, settings)
        awaitUntil { viewModel.state.value.total == 451 }

        settings.setFilter(MediaFilter.VIDEOS)
        awaitUntil { viewModel.state.value.total == 1 }

        assertEquals(1, viewModel.state.value.loadedItems().size)
        assertEquals(MediaType.VIDEO, viewModel.state.value.loadedItems().single().type)
        assertEquals("1:05", Formatters.duration(viewModel.state.value.loadedItems().single().durationMs))
    }

    @Test
    fun submitDeleteResultRefreshesOnlyWhenNotEmpty() = runTest(main.testDispatcher) {
        val repository = newRepository(12)
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.total == 12 }

        viewModel.submitDeleteResult(emptyList())
        advanceUntilIdle()
        assertEquals(12, viewModel.state.value.total)

        repository.remove(repository.all().first().uri)
        viewModel.submitDeleteResult(listOf("gone"))
        awaitUntil { viewModel.state.value.total == 11 }
        assertEquals(11, viewModel.state.value.total)
    }

    @Test
    fun theInitialFocusIsTheFirstItemWhenNothingWasFocused() = runTest(main.testDispatcher) {
        val repository = newRepository(5)
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        assertNotNull(viewModel.state.value.focusUri)
        assertEquals(repository.page(LibraryQuery(), 0, 1).single().uri, viewModel.state.value.focusUri)
    }

    @Test
    fun refreshReloadsThePagedWindowAndKeepsFocusBeyondPageOne() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        repeat(2) {
            viewModel.loadMore()
            advanceUntilIdle()
        }
        awaitUntil { viewModel.state.value.loadedItems().size == 450 }

        val before = viewModel.state.value.loadedItems()
        val focused = before[250]
        viewModel.focus(focused.uri)

        repository.remove(before[5].uri)
        repository.emitChange()
        awaitUntil { viewModel.state.value.total == 449 && !viewModel.state.value.loading }
        awaitUntil { viewModel.state.value.loadedItems().size == 449 }

        assertEquals(449, viewModel.state.value.loadedItems().size)
        assertEquals(focused.uri, viewModel.state.value.focusUri)
    }

    @Test
    fun anAppendFailureKeepsTheCurrentWindowAndRetryLoadsItAgain() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.loadedItems().size == 200 }
        val previous = viewModel.state.value.loadedItems()

        repository.unavailable = true
        viewModel.loadMore()
        awaitUntil { viewModel.state.value.unavailable }
        assertEquals(previous, viewModel.state.value.loadedItems())
        assertFalse(viewModel.state.value.loadingMore)

        repository.unavailable = false
        viewModel.refresh()
        awaitUntil { !viewModel.state.value.unavailable }
        viewModel.loadMore()
        awaitUntil { viewModel.state.value.loadedItems().size == 400 }
    }

    @Test
    fun refreshAndLoadMoreTogetherDoNotSkipOrDuplicateItems() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val viewModel = newViewModel(repository, newSettings())
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        viewModel.loadMore()
        awaitUntil { viewModel.state.value.loadedItems().size == 400 }
        val expected = repository.page(LibraryQuery(), 0, 400).map { it.uri }

        // loadMore must be refused synchronously while refresh owns the window.
        viewModel.refresh()
        viewModel.loadMore()
        advanceUntilIdle()
        awaitUntil {
            !viewModel.state.value.loading &&
                !viewModel.state.value.loadingMore &&
                viewModel.state.value.loadedItems().size == 400
        }

        val uris = viewModel.state.value.loadedItems().map { it.uri }
        assertEquals(400, uris.size)
        assertEquals(400, uris.distinct().size)
        assertEquals(expected, uris)
    }

    @Test
    fun restoresTheLoadedWindowAndFocusAfterProcessDeath() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val item250 = repository.page(LibraryQuery(), 250, 1).single()
        val savedStateHandle = SavedStateHandle(
            mapOf(
                "focusUri" to item250.uri,
                "loadedCount" to 400,
            ),
        )
        val viewModel = newViewModel(
            repository = repository,
            settings = newSettings(),
            savedStateHandle = savedStateHandle,
        )

        awaitUntil {
            !viewModel.state.value.loading && viewModel.state.value.loadedItems().size == 400
        }

        assertEquals(400, viewModel.state.value.loadedItems().size)
        assertEquals(item250.uri, viewModel.state.value.focusUri)
        assertTrue(viewModel.state.value.loadedItems().any { it.uri == item250.uri })
    }

    @Test
    fun accessTransitionsReloadTheGrid() = runTest(main.testDispatcher) {
        val repository = newRepository()
        val accessStore = AccessStateStore()
        val viewModel = newViewModel(repository, newSettings(), accessStore)
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }

        // NotRequested -> Full is not a visible transition, so it does not reload.
        accessStore.update(AccessState.Full)
        advanceUntilIdle()
        assertEquals(450, viewModel.state.value.total)

        val newlyVisible = galleryItem(
            index = 10_000,
            timelineAtEpochSec = FIXED_LIBRARY_TIMELINE + 10,
        )
        repository.add(newlyVisible)

        // Full -> Partial can change the visible rows with no repository change.
        accessStore.update(AccessState.Partial)
        awaitUntil { viewModel.state.value.total == 451 }

        assertTrue(viewModel.state.value.partialAccess)
        assertTrue(viewModel.state.value.loadedItems().any { it.uri == newlyVisible.uri })
    }

    @Test
    fun deniedToPartialRegrantRefreshesTheRetainedGrid() = runTest(main.testDispatcher) {
        val repository = newRepository(3)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, newSettings(), accessStore)
        awaitUntil { viewModel.state.value.total == 3 }

        accessStore.update(AccessState.Denied)
        advanceUntilIdle()

        // Partial access can expose a row the Full window did not have; no
        // content-observer event accompanies the re-selection.
        repository.add(galleryItem(10_000, name = "newly-selected.jpg"))
        accessStore.update(AccessState.Partial)
        awaitUntil { viewModel.state.value.total == 4 }

        assertTrue(viewModel.state.value.partialAccess)
        assertTrue(viewModel.state.value.loadedItems().any { it.name == "newly-selected.jpg" })
    }

    @Test
    fun deniedToFullRegrantRefreshesTheRetainedGrid() = runTest(main.testDispatcher) {
        val repository = newRepository(3)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, newSettings(), accessStore)
        awaitUntil { viewModel.state.value.total == 3 }

        accessStore.update(AccessState.Denied)
        advanceUntilIdle()

        repository.add(galleryItem(10_000, name = "granted.jpg"))
        accessStore.update(AccessState.Full)
        awaitUntil { viewModel.state.value.total == 4 }

        assertFalse(viewModel.state.value.partialAccess)
        assertTrue(viewModel.state.value.loadedItems().any { it.name == "granted.jpg" })
    }

    @Test
    fun aSelectionRequestEntersSelectionOnThatItem() = runTest(main.testDispatcher) {
        val repository = newRepository(5)
        val selection = SelectionController()
        val viewModel = newViewModel(
            repository = repository,
            settings = newSettings(),
            selectionController = selection,
        )
        awaitUntil { viewModel.state.value.groups.isNotEmpty() }
        val target = viewModel.state.value.loadedItems()[3]

        selection.requestSelect(target.uri)
        awaitUntil { viewModel.state.value.selectionMode }

        assertEquals(target.uri, viewModel.state.value.focusUri)
        assertEquals(listOf(target.uri), viewModel.state.value.selectedUris)
        assertNull(selection.pending.value)
    }

    @Test
    fun aSelectionRequestMadeBeforeTheCollectorExistsIsConsumedExactlyOnce() =
        runTest(main.testDispatcher) {
            val repository = newRepository(5)
            val target = repository.page(LibraryQuery(), 2, 1).single()
            val selection = SelectionController()
            // The cold-restored Actions route can Select before the Photos VM
            // has ever been created.
            selection.requestSelect(target.uri)

            val viewModel = newViewModel(
                repository = repository,
                settings = newSettings(),
                selectionController = selection,
            )
            awaitUntil { viewModel.state.value.selectionMode }

            assertEquals(target.uri, viewModel.state.value.focusUri)
            assertEquals(listOf(target.uri), viewModel.state.value.selectedUris)
            assertNull(selection.pending.value)

            advanceUntilIdle()
            assertTrue(viewModel.state.value.selectionMode)
            assertEquals(listOf(target.uri), viewModel.state.value.selectedUris)
        }
}
