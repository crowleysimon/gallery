package com.crowleysimon.gallery.ui.screens.favorites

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
import com.crowleysimon.gallery.data.MediaItems
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.DateGroupLabel
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.Month
import java.time.ZoneOffset
import java.util.UUID
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.ui.screens.actions.ActionsViewModel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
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
class FavoritesFlowTest {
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
        repository: MediaRepository,
        favorites: FavoritesRepository,
        accessStore: AccessStateStore,
        settings: SettingsStore = newSettings(),
        coordinator: DeleteCoordinator = DeleteCoordinator(FakeMediaDeleter(sender())),
        messages: MessageStore = MessageStore(),
        ioDispatcher: CoroutineDispatcher = main.testDispatcher,
    ) = FavoritesViewModel(
        favorites = favorites,
        repository = repository,
        settings = settings,
        clock = clock,
        accessStore = accessStore,
        savedStateHandle = androidx.lifecycle.SavedStateHandle(),
        ioDispatcher = ioDispatcher,
        deleteCoordinator = coordinator,
        messageStore = messages,
    )

    private fun favorite(uri: String, addedAt: String) =
        FavoriteEntity(uri, Instant.parse(addedAt).epochSecond)

    private fun FavoritesUiState.loadedItems() = groups.flatMap { it.items }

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

    @Test
    fun largeFavoritesUseBatchedResolutionKeepOrderAndAppendPages() = runTest(main.testDispatcher) {
        val items = (0 until 425).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val entities = items.mapIndexed { index, item ->
            favorite(item.uri, Instant.parse("2026-10-20T10:00:00Z").minusSeconds(index.toLong()).toString())
        }
        val dao = FakeFavoriteDao(entities)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, FavoritesRepository(dao, clock), accessStore)
        awaitUntil { viewModel.state.value.total == 200 }
        assertEquals(1, repository.batchRequests.size)
        assertEquals(200, repository.batchRequests.single().size)
        assertEquals(entities.take(200).map { it.uri }, viewModel.state.value.loadedItems().map { it.uri })
        viewModel.loadMore()
        awaitUntil { viewModel.state.value.loadedItems().size >= 400 }
        assertEquals(2, repository.batchRequests.size)
        assertEquals(200, repository.batchRequests[1].size)
        assertEquals(entities.take(400).map { it.uri }, viewModel.state.value.loadedItems().map { it.uri })
    }

    @Test
    fun cachedMetadataIsReusedUntilMediaStoreInvalidatesIt() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val repository = FakeMediaRepository(listOf(item))
        val dao = FakeFavoriteDao(listOf(favorite(item.uri, "2026-10-20T09:00:00Z")))
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, FavoritesRepository(dao, clock), accessStore)
        awaitUntil { viewModel.state.value.total == 1 }
        assertEquals(1, repository.batchRequests.size)

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals("Same media metadata stays cached", 1, repository.batchRequests.size)

        repository.emitChange()
        awaitUntil { repository.batchRequests.size == 2 }
        assertEquals(listOf(item.uri), repository.batchRequests.last())
    }

    @Test
    fun partialBatchFailureRetainsLastSnapshotAndNeverDeletesFavorites() = runTest(main.testDispatcher) {
        val items = (0 until 202).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val dao = FakeFavoriteDao(items.mapIndexed { index, item ->
            favorite(item.uri, Instant.parse("2026-10-20T10:00:00Z").minusSeconds(index.toLong()).toString())
        })
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, FavoritesRepository(dao, clock), accessStore)
        awaitUntil { viewModel.state.value.total == 200 }
        val previous = viewModel.state.value.loadedItems()
        repository.unavailableUris = setOf(items[201].uri)
        viewModel.loadMore()
        awaitUntil { viewModel.state.value.unavailable }
        assertEquals(previous, viewModel.state.value.loadedItems())
        assertEquals(202, dao.current().size)
        repository.unavailableUris = emptySet()
        viewModel.refresh()
        awaitUntil { !viewModel.state.value.unavailable }
        assertEquals(202, dao.current().size)
    }

    @Test
    fun favoritesKeepAddedAtOrderAndGroupByTheFavoritedDate() = runTest(main.testDispatcher) {
        val today = galleryItem(0, name = "today.jpg", timelineAtEpochSec = 1_500_000_000L)
        val yesterday = galleryItem(1, name = "yesterday.jpg", timelineAtEpochSec = 1_700_000_000L)
        val lastYear = galleryItem(2, name = "last-year.jpg", timelineAtEpochSec = 1_600_000_000L)
        val repository = FakeMediaRepository(listOf(today, yesterday, lastYear))
        val dao = FakeFavoriteDao(
            listOf(
                favorite(lastYear.uri, "2025-10-16T09:00:00Z"),
                favorite(yesterday.uri, "2026-10-19T09:00:00Z"),
                favorite(today.uri, "2026-10-20T09:00:00Z"),
            ),
        )
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }

        val viewModel = newViewModel(repository, FavoritesRepository(dao, clock), accessStore)
        awaitUntil { viewModel.state.value.total == 3 }

        val state = viewModel.state.value
        assertEquals(listOf(today, yesterday, lastYear), state.loadedItems())
        assertEquals(
            listOf(
                DateGroupLabel.Today,
                DateGroupLabel.Yesterday,
                DateGroupLabel.MonthYear(Month.OCTOBER, 2025),
            ),
            state.groups.map { it.title },
        )
        assertEquals(listOf(today, yesterday, lastYear).map { it.uri }.toSet(), state.favoriteUris)
        assertFalse(state.partialAccess)
    }

    @Test
    fun aTransientlyEmptyLookupNeverPrunesTheWholeFavoriteBatch() = runTest(main.testDispatcher) {
        val valid = galleryItem(0, name = "valid.jpg")
        val gone = galleryItem(1, name = "gone.jpg")
        val delegate = FakeMediaRepository(listOf(valid))
        val repository = FlakyItemsRepository(delegate)
        val dao = FakeFavoriteDao(
            listOf(
                favorite(gone.uri, "2026-10-20T09:00:00Z"),
                favorite(valid.uri, "2026-10-19T09:00:00Z"),
            ),
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }

        repository.itemsUnavailable = true
        val viewModel = newViewModel(repository, favorites, accessStore)

        // Unavailable returns no resolved rows but never treats them as missing.
        awaitUntil { !viewModel.state.value.loading && viewModel.state.value.unavailable }
        assertTrue(viewModel.state.value.loadedItems().isEmpty())
        advanceUntilIdle()
        assertEquals(2, dao.current().size)
        assertEquals(setOf(valid.uri, gone.uri), dao.current().map { it.uri }.toSet())

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(2, dao.current().size)

        // The provider recovers: now a genuinely dangling row may be pruned.
        repository.itemsUnavailable = false
        viewModel.refresh()
        awaitUntil { viewModel.state.value.total == 1 }
        awaitUntil { dao.current().map { it.uri } == listOf(valid.uri) }
        assertEquals(1, dao.current().size)
    }

    @Test
    fun fullAccessPrunesDanglingFavorites() = runTest(main.testDispatcher) {
        val valid = galleryItem(0)
        val repository = FakeMediaRepository(listOf(valid))
        val dao = FakeFavoriteDao(
            listOf(
                favorite("content://gone", "2026-10-20T09:00:00Z"),
                favorite(valid.uri, "2026-10-19T09:00:00Z"),
            ),
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }

        val viewModel = newViewModel(repository, favorites, accessStore)
        awaitUntil { viewModel.state.value.total == 1 }
        awaitUntil { dao.current().size == 1 }

        assertEquals(listOf(valid.uri), dao.current().map { it.uri })
        assertEquals(listOf(valid), viewModel.state.value.loadedItems())
    }

    @Test
    fun partialAccessKeepsDanglingFavoritesAndDoesNotPrune() = runTest(main.testDispatcher) {
        val valid = galleryItem(0)
        val repository = FakeMediaRepository(listOf(valid))
        val dao = FakeFavoriteDao(
            listOf(
                favorite("content://gone", "2026-10-20T09:00:00Z"),
                favorite(valid.uri, "2026-10-19T09:00:00Z"),
            ),
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Partial) }

        val viewModel = newViewModel(repository, favorites, accessStore)
        awaitUntil { viewModel.state.value.total == 1 }
        advanceUntilIdle()

        assertTrue(viewModel.state.value.partialAccess)
        assertEquals(2, dao.current().size)

        assertEquals(2, dao.current().size)

        accessStore.update(AccessState.Full)
        awaitUntil { dao.current().size == 1 }
    }

    @Test
    fun unfavoritingRemovesTheItemAndFocusesTheNearest() = runTest(main.testDispatcher) {
        val items = (0 until 3).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val dao = FakeFavoriteDao(
            items.mapIndexed { index, item ->
                favorite(item.uri, "2026-10-20T0${8 - index}:00:00Z")
            },
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, favorites, accessStore)
        awaitUntil { viewModel.state.value.total == 3 }

        viewModel.focus(items[1].uri)
        favorites.toggle(items[1].uri)
        awaitUntil { viewModel.state.value.total == 2 }

        assertEquals(listOf(items[0], items[2]), viewModel.state.value.loadedItems())
        assertEquals(items[2].uri, viewModel.state.value.focusUri)
        assertEquals(setOf(items[0].uri, items[2].uri), viewModel.state.value.favoriteUris)
    }

    @Test
    fun accessTransitionsReloadAndOnlyPruneWhenFull() = runTest(main.testDispatcher) {
        val removed = galleryItem(0)
        val kept = galleryItem(1)
        val repository = FakeMediaRepository(listOf(removed, kept))
        val dao = FakeFavoriteDao(
            listOf(
                favorite(removed.uri, "2026-10-20T09:00:00Z"),
                favorite(kept.uri, "2026-10-19T09:00:00Z"),
            ),
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = newViewModel(repository, favorites, accessStore)
        awaitUntil { viewModel.state.value.total == 2 }

        // The row disappears without a ContentObserver event, as happens when a
        // different selection is made under partial access.
        repository.remove(removed.uri)
        accessStore.update(AccessState.Partial)
        awaitUntil { viewModel.state.value.total == 1 }
        assertEquals(2, dao.current().size)

        accessStore.update(AccessState.Full)
        awaitUntil { dao.current().size == 1 }
        assertEquals(listOf(kept.uri), dao.current().map { it.uri })
    }

    @Test
    fun aDeniedToFullTransitionReloadsAndPrunes() = runTest(main.testDispatcher) {
        val kept = galleryItem(0)
        val repository = FakeMediaRepository(listOf(kept))
        val dao = FakeFavoriteDao(
            listOf(
                favorite("content://gone", "2026-10-20T09:00:00Z"),
                favorite(kept.uri, "2026-10-19T09:00:00Z"),
            ),
        )
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Denied) }
        val viewModel = newViewModel(repository, favorites, accessStore)
        awaitUntil { viewModel.state.value.total == 1 }
        advanceUntilIdle()
        assertEquals(2, dao.current().size)

        accessStore.update(AccessState.Full)
        awaitUntil { dao.current().size == 1 }
        assertEquals(listOf(kept.uri), dao.current().map { it.uri })
    }

    @Test
    fun anInFlightFullRefreshCannotPruneAFavoriteAddedWhileItResolves() =
        runTest(main.testDispatcher) {
            val kept = galleryItem(0, name = "kept.jpg")
            val gone = galleryItem(1, name = "gone.jpg")
            val added = galleryItem(2, name = "added.jpg")
            val repository = GatedItemsRepository(FakeMediaRepository(listOf(kept, added)))
            val dao = FakeFavoriteDao(
                listOf(
                    favorite(kept.uri, "2026-10-20T09:00:00Z"),
                    favorite(gone.uri, "2026-10-19T09:00:00Z"),
                ),
            )
            val favorites = FavoritesRepository(dao, clock)
            val accessStore = AccessStateStore().apply { update(AccessState.Full) }
            val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
            try {
                repository.blockItems()
                val viewModel = newViewModel(
                    repository,
                    favorites,
                    accessStore,
                    ioDispatcher = io,
                )
                awaitUntil("items() never started") { repository.itemsInFlight }

                favorites.toggle(added.uri)
                advanceUntilIdle()
                repository.release()

                awaitUntil("the added favorite was pruned") {
                    dao.current().any { it.uri == added.uri }
                }
                awaitUntil { dao.current().none { it.uri == gone.uri } }
                advanceUntilIdle()
                assertTrue(dao.current().any { it.uri == added.uri })
                assertFalse(dao.current().any { it.uri == gone.uri })
                awaitUntil { viewModel.state.value.loadedItems().any { it.uri == added.uri } }
            } finally {
                io.close()
            }
        }

    @Test
    fun anInFlightPartialRefreshNeverPrunesDanglingOrNewFavorites() =
        runTest(main.testDispatcher) {
            val kept = galleryItem(0, name = "kept.jpg")
            val gone = galleryItem(1, name = "gone.jpg")
            val added = galleryItem(2, name = "added.jpg")
            val repository = GatedItemsRepository(FakeMediaRepository(listOf(kept, added)))
            val dao = FakeFavoriteDao(
                listOf(
                    favorite(kept.uri, "2026-10-20T09:00:00Z"),
                    favorite(gone.uri, "2026-10-19T09:00:00Z"),
                ),
            )
            val favorites = FavoritesRepository(dao, clock)
            val accessStore = AccessStateStore().apply { update(AccessState.Partial) }
            val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
            try {
                repository.blockItems()
                val viewModel = newViewModel(
                    repository,
                    favorites,
                    accessStore,
                    ioDispatcher = io,
                )
                awaitUntil("items() never started") { repository.itemsInFlight }

                favorites.toggle(added.uri)
                advanceUntilIdle()
                repository.release()

                awaitUntil {
                    dao.current().map { it.uri }.toSet() ==
                        setOf(added.uri, kept.uri, gone.uri)
                }
                advanceUntilIdle()
                assertEquals(3, dao.current().size)
                assertTrue(viewModel.state.value.partialAccess)
            } finally {
                io.close()
            }
        }

    @Test
    fun anApprovedDeleteRefreshesAndPrunesTheFavorite() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val repository = FakeMediaRepository(listOf(item))
        val dao = FakeFavoriteDao(listOf(favorite(item.uri, "2026-10-20T09:00:00Z")))
        val favorites = FavoritesRepository(dao, clock)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = newViewModel(repository, favorites, accessStore, coordinator = coordinator)
        awaitUntil { viewModel.state.value.total == 1 }

        repository.remove(item.uri)
        coordinator.request(listOf(item.uri))
        coordinator.onConsentResult(approved = true)
        awaitUntil { viewModel.state.value.total == 0 }
        awaitUntil { dao.current().isEmpty() }
    }

    @Test
    fun aDeniedDeleteKeepsTheItemAndShowsTheDenialMessage() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val repository = FakeMediaRepository(listOf(item))
        val favorites = FavoritesRepository(
            FakeFavoriteDao(listOf(favorite(item.uri, "2026-10-20T09:00:00Z"))),
            clock,
        )
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val messages = MessageStore()
        val seen = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            messages.messages.collect { seen += it }
        }
        val viewModel = newViewModel(
            repository,
            favorites,
            accessStore,
            coordinator = coordinator,
            messages = messages,
        )
        awaitUntil { viewModel.state.value.total == 1 }

        coordinator.request(listOf(item.uri))
        coordinator.onConsentResult(approved = false)
        runCurrent()
        awaitUntil { seen.isNotEmpty() }

        assertEquals(listOf(R.string.delete_denied), seen)
        assertEquals(1, viewModel.state.value.total)
    }

    @Test
    fun togglingFromTheActionsMenuAddsAndRemovesTheTabItemImmediately() =
        runTest(main.testDispatcher) {
            val item = galleryItem(0)
            val repository = FakeMediaRepository(listOf(item))
            val dao = FakeFavoriteDao()
            val favorites = FavoritesRepository(dao, clock)
            val accessStore = AccessStateStore().apply { update(AccessState.Full) }
            val tab = newViewModel(repository, favorites, accessStore)
            val actions = ActionsViewModel(
                repository = repository,
                favorites = favorites,
                selectionController = SelectionController(),
                ioDispatcher = main.testDispatcher,
            )
            actions.start(listOf(item.uri))
            awaitUntil { !actions.state.value.loading }
            awaitUntil { tab.state.value.total == 0 }

            actions.toggleFavorite()
            awaitUntil { tab.state.value.total == 1 }
            assertEquals(listOf(item), tab.state.value.loadedItems())

            actions.toggleFavorite()
            awaitUntil { tab.state.value.total == 0 }
        }

    @Test
    fun mediaChangeDuringEquivalentUncachedWindowStillRevalidates() = runTest(main.testDispatcher) {
        val original = galleryItem(0, name = "old-name.jpg")
        val updated = galleryItem(0, name = "updated-name.jpg")
        val delegate = FakeMediaRepository(listOf(original))
        val repository = GatedItemsRepository(delegate)
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val favorites = FavoritesRepository(
            FakeFavoriteDao(listOf(favorite(original.uri, "2026-10-20T10:00:00Z"))),
            clock,
        )
        repository.blockItems()
        val viewModel = newViewModel(
            repository,
            favorites,
            AccessStateStore().apply { update(AccessState.Full) },
            ioDispatcher = io,
        )
        try {
            awaitUntil { repository.itemsInFlight }
            delegate.remove(original.uri)
            delegate.add(updated)
            delegate.emitChange()
            runCurrent()

            repository.release()
            awaitUntil { viewModel.state.value.loadedItems().singleOrNull()?.name == updated.name }

            assertEquals("metadata change must bypass the old equivalent in-flight window", 2, delegate.batchRequests.size)
            assertFalse(viewModel.state.value.unavailable)
        } finally {
            repository.release()
            io.close()
        }
    }

    @Test
    fun gridColumnsFollowSettings() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val settings = newSettings()
        val favorites = FavoritesRepository(
            FakeFavoriteDao(listOf(favorite(item.uri, "2026-10-20T09:00:00Z"))),
            clock,
        )
        val viewModel = newViewModel(
            FakeMediaRepository(listOf(item)),
            favorites,
            AccessStateStore().apply { update(AccessState.Full) },
            settings = settings,
        )
        awaitUntil { viewModel.state.value.total == 1 }

        settings.setGridColumns(2)
        awaitUntil { viewModel.state.value.columns == 2 }
    }
}

/** Simulates a transient provider failure: a non-empty batch resolves to nothing. */
private class FlakyItemsRepository(
    private val delegate: MediaRepository,
) : MediaRepository by delegate {
    @Volatile
    var itemsUnavailable = false

    override fun itemsResult(uris: Collection<String>): MediaResult<MediaItems> =
        if (itemsUnavailable) MediaResult.Unavailable() else delegate.itemsResult(uris)
}

/** Blocks [items] on a real IO thread so a favorite can be toggled mid-refresh. */
private class GatedItemsRepository(
    private val delegate: MediaRepository,
) : MediaRepository by delegate {
    private val gate = CountDownLatch(1)

    @Volatile
    private var gated = false

    @Volatile
    var itemsInFlight = false
        private set

    fun blockItems() {
        gated = true
    }

    fun release() {
        gate.countDown()
    }

    override fun itemsResult(uris: Collection<String>): MediaResult<MediaItems> {
        if (gated) {
            itemsInFlight = true
            try {
                gate.await(5, TimeUnit.SECONDS)
            } finally {
                itemsInFlight = false
            }
        }
        return delegate.itemsResult(uris)
    }
}
