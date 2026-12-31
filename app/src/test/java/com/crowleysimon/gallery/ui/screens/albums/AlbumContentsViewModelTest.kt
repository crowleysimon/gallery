package com.crowleysimon.gallery.ui.screens.albums

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.MainActivity
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.FavoriteEntity
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.*
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlbumContentsViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun newSettings(): SettingsStore {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        return SettingsStore(dataStore)
    }

    private fun sender(): IntentSender = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    ).intentSender

    private fun newViewModel(
        repository: FakeMediaRepository,
        settings: SettingsStore = newSettings(),
        dao: FakeFavoriteDao = FakeFavoriteDao(),
        coordinator: DeleteCoordinator = DeleteCoordinator(FakeMediaDeleter(sender())),
        messages: MessageStore = MessageStore(),
        accessStore: AccessStateStore = AccessStateStore(),
    ) = AlbumContentsViewModel(
        repository = repository,
        favorites = FavoritesRepository(dao, clock),
        settings = settings,
        clock = clock,
        accessStore = accessStore,
        savedStateHandle = androidx.lifecycle.SavedStateHandle(),
        ioDispatcher = main.testDispatcher,
        deleteCoordinator = coordinator,
        messageStore = messages,
    )

    private fun camera(count: Int) = (0 until count).map {
        galleryItem(it, bucketId = "camera", bucketName = "Camera")
    }

    private fun TestScope.awaitUntil(
        message: String = "state did not settle",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(5)
        }
        advanceUntilIdle()
        assertTrue(message, predicate())
    }

    private fun AlbumContentsUiState.loadedItems() = groups.flatMap { it.items }

    @Test
    fun startScopesTheQueryToTheBucketAndUsesItsNameAsTheTitle() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            camera(3) + listOf(
                galleryItem(10, bucketId = "trips", bucketName = "Trips"),
                galleryItem(11, bucketId = "trips", bucketName = "Trips"),
            ),
        )
        val viewModel = newViewModel(repository)

        viewModel.start("camera")
        awaitUntil { !viewModel.state.value.loading && viewModel.state.value.total > 0 }

        val state = viewModel.state.value
        assertEquals(3, state.total)
        assertEquals("Camera", state.title)
        assertTrue(state.loadedItems().all { it.bucketId == "camera" })
        assertEquals(
            repository.page(LibraryQuery(bucketId = "camera"), 0, 200),
            state.loadedItems(),
        )
    }

    @Test
    fun aPartialToFullTransitionReloadsTheAlbum() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(2))
        val accessStore = AccessStateStore().apply { update(AccessState.Partial) }
        val viewModel = newViewModel(repository, accessStore = accessStore)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 2 }

        repository.add(galleryItem(50, bucketId = "camera", bucketName = "Camera"))
        accessStore.update(AccessState.Full)
        awaitUntil { viewModel.state.value.total == 3 }
    }

    @Test
    fun reopeningTheSameBucketAfterAnAccessChangeReloadsIt() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(2))
        val accessStore = AccessStateStore().apply { update(AccessState.Partial) }
        val viewModel = newViewModel(repository, accessStore = accessStore)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 2 }

        accessStore.update(AccessState.Full)
        advanceUntilIdle()
        // A row without a ContentObserver event still has to appear when the
        // bucket is entered again under the new grant.
        repository.add(galleryItem(51, bucketId = "camera", bucketName = "Camera"))
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 3 }
    }

    @Test
    fun anEmptyAlbumKeepsTheNameSuppliedByTheAlbumsList() = runTest(main.testDispatcher) {
        val viewModel = newViewModel(FakeMediaRepository())

        viewModel.start("bucket-internal-id", "Holidays")
        awaitUntil { !viewModel.state.value.loading }

        assertEquals("Holidays", viewModel.state.value.title)
    }

    @Test
    fun deletingTheLastItemKeepsTheKnownBucketName() = runTest(main.testDispatcher) {
        val only = galleryItem(0, bucketId = "camera", bucketName = "Camera")
        val repository = FakeMediaRepository(listOf(only))
        val viewModel = newViewModel(repository)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 1 }

        repository.remove(only.uri)
        repository.emitChange()
        awaitUntil { viewModel.state.value.total == 0 }

        assertEquals("Camera", viewModel.state.value.title)
    }

    @Test
    fun loadMoreAppendsTheRestOfTheBucketWithoutDuplicates() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(250) + camera(3).map {
            it.copy(id = it.id + 1_000, uri = it.uri + "x")
        })
        val viewModel = newViewModel(repository)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.loadedItems().size == 200 }

        viewModel.loadMore()
        awaitUntil { viewModel.state.value.loadedItems().size == 253 }

        assertEquals(253, viewModel.state.value.total)
        assertEquals(253, viewModel.state.value.loadedItems().map { it.uri }.distinct().size)
        assertFalse(viewModel.state.value.loadingMore)
    }

    @Test
    fun anAlbumAppendFailureRetainsItsWindowAndCanBeRetried() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(253))
        val viewModel = newViewModel(repository)
        viewModel.start("camera")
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
        awaitUntil { viewModel.state.value.loadedItems().size == 253 }
    }

    @Test
    fun favoriteStarsFollowTheFavoritesFlow() = runTest(main.testDispatcher) {
        val items = camera(3)
        val repository = FakeMediaRepository(items)
        val dao = FakeFavoriteDao()
        val viewModel = newViewModel(repository, dao = dao)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.loadedItems().size == 3 }

        val favorites = FavoritesRepository(dao, clock)
        favorites.toggle(items[1].uri)
        awaitUntil { items[1].uri in viewModel.state.value.favoriteUris }

        favorites.toggle(items[1].uri)
        awaitUntil { viewModel.state.value.favoriteUris.isEmpty() }
    }

    @Test
    fun filterAndSortChangesReloadTheSameAlbum() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(
                galleryItem(0, bucketId = "camera"),
                galleryItem(1, bucketId = "camera", type = MediaType.VIDEO, durationMs = 5_000),
            ),
        )
        val settings = newSettings()
        val viewModel = newViewModel(repository, settings)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 2 }

        settings.setFilter(MediaFilter.VIDEOS)
        awaitUntil { viewModel.state.value.total == 1 }
        assertEquals(MediaType.VIDEO, viewModel.state.value.loadedItems().single().type)

        settings.setFilter(MediaFilter.ALL)
        settings.setSort(SortOrder.OLDEST)
        awaitUntil {
            viewModel.state.value.total == 2 &&
                viewModel.state.value.loadedItems().first().id == 2L
        }
    }

    @Test
    fun repositoryRefreshKeepsTheNearestItemFocused() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(12))
        val viewModel = newViewModel(repository)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.loadedItems().size == 12 }

        val before = viewModel.state.value.loadedItems()
        val focused = before[5]
        val expected = before[6]
        viewModel.focus(focused.uri)

        repository.remove(focused.uri)
        repository.emitChange()
        awaitUntil { viewModel.state.value.focusUri == expected.uri }

        assertFalse(viewModel.state.value.loadedItems().any { it.uri == focused.uri })
        assertEquals(11, viewModel.state.value.total)
    }

    @Test
    fun anApprovedDeleteRefreshesTheAlbum() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(4))
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = newViewModel(repository, coordinator = coordinator)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 4 }

        val target = repository.all()[1]
        repository.remove(target.uri)
        coordinator.request(listOf(target.uri))
        coordinator.onConsentResult(approved = true)
        awaitUntil { viewModel.state.value.total == 3 }

        assertFalse(viewModel.state.value.loadedItems().any { it.uri == target.uri })
    }

    @Test
    fun aDeniedDeleteShowsTheDenialMessageAndKeepsTheItems() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(camera(2))
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val messages = MessageStore()
        val seen = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            messages.messages.collect { seen += it }
        }
        val viewModel = newViewModel(repository, coordinator = coordinator, messages = messages)
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 2 }

        coordinator.request(listOf(repository.all().first().uri))
        coordinator.onConsentResult(approved = false)
        runCurrent()
        awaitUntil { seen.isNotEmpty() }

        assertEquals(listOf(R.string.delete_denied), seen)
        assertEquals(2, viewModel.state.value.total)
    }

    @Test
    fun gridColumnsFollowSettingsAndFavoritesFlowIsSeeded() = runTest(main.testDispatcher) {
        val items = camera(1)
        val settings = newSettings()
        val dao = FakeFavoriteDao(
            listOf(FavoriteEntity(items.first().uri, 1_000)),
        )
        val viewModel = newViewModel(
            FakeMediaRepository(items),
            settings = settings,
            dao = dao,
        )
        viewModel.start("camera")
        awaitUntil { viewModel.state.value.total == 1 }

        assertEquals(setOf(items.first().uri), viewModel.state.value.favoriteUris)
        settings.setGridColumns(2)
        awaitUntil { viewModel.state.value.columns == 2 }
    }
}
