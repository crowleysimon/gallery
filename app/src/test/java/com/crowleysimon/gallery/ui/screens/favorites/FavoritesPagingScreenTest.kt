package com.crowleysimon.gallery.ui.screens.favorites

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.FavoriteEntity
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.favorites.FavoritesPagingRobot
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritesPagingScreenTest {
    private val main = MainDispatcherRule(UnconfinedTestDispatcher())
    private val paging = FavoritesPagingRobot()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(main).around(paging)

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun actualFavoritesGridScrollPastBoundaryLoadsAnotherBoundedBatch() {
        val items = (0 until 225).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val favorites = FavoritesRepository(
            FakeFavoriteDao(items.mapIndexed { index, item ->
                FavoriteEntity(item.uri, 1_000L - index)
            }),
            Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC),
        )
        val access = AccessStateStore().apply { update(AccessState.Full) }
        val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { File(temp.root, "settings.preferences_pb") }
        val viewModel = FavoritesViewModel(
            favorites = favorites,
            repository = repository,
            settings = SettingsStore(store),
            clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC),
            accessStore = access,
            ioDispatcher = Dispatchers.Unconfined,
            deleteCoordinator = DeleteCoordinator(FakeMediaDeleter()),
            messageStore = MessageStore(),
            savedStateHandle = SavedStateHandle(),
        )
        paging.showRoute(
            onActivate = {},
            onCall = {},
            onTabSelected = {},
            onSelectMore = {},
            onExit = {},
            onActions = {},
            viewModel = viewModel,
        )
        paging.waitUntil(timeoutMillis = 5_000) {
            viewModel.state.value.groups.sumOf { it.items.size } == 200
        }

        paging.scrollToNextPageBoundary()

        paging.waitUntil(timeoutMillis = 5_000) {
            viewModel.state.value.groups.sumOf { it.items.size } > 200
        }
        assertEquals(225, viewModel.state.value.groups.sumOf { it.items.size })
        assertEquals(200, repository.batchRequests.first().size)
        assertTrue(repository.batchRequests.all { it.size in 1..200 })
        val requested = repository.batchRequests.flatten()
        assertEquals(
            "Provider windows: ${repository.batchRequests.map { listOf(it.size, it.first(), it.last()) }}",
            225,
            requested.size,
        )
        assertEquals(requested.size, requested.toSet().size)
        assertEquals(items.map { it.uri }.toSet(), viewModel.state.value.favoriteUris)
        assertTrue(repository.batchRequests.all { it.size <= 200 })
        assertTrue(repository.batchRequests.last().none { uri ->
            repository.batchRequests.first().contains(uri)
        })
    }
}
