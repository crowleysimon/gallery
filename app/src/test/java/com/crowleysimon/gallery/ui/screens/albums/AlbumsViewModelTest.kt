package com.crowleysimon.gallery.ui.screens.albums

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class AlbumsViewModelTest {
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
        repository: FakeMediaRepository,
        settings: SettingsStore = newSettings(),
        accessStore: AccessStateStore = AccessStateStore(),
    ) = AlbumsViewModel(
        repository = repository,
        settings = settings,
        accessStore = accessStore,
        ioDispatcher = main.testDispatcher,
    )

    private fun TestScope.awaitUntil(
        message: String = "state did not settle",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 3_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(5)
        }
        advanceUntilIdle()
        assertTrue(message, predicate())
    }

    @Test
    fun bucketsAreSortedByLatestActivityAndEmptyBucketsNeverRender() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository()
        repository.bucketsOverride = {
            listOf(
                Bucket("old", "Old", 2, "content://old", 100),
                Bucket("empty", "Empty", 0, null, 900),
                Bucket("new", "New", 3, "content://new", 800),
                Bucket("middle", "Middle", 1, "content://middle", 400),
            )
        }

        val viewModel = newViewModel(repository)
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(
            listOf("new", "middle", "old"),
            viewModel.state.value.buckets.map { it.id },
        )
    }

    @Test
    fun filterChangesReloadTheBucketList() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(
                galleryItem(0, bucketId = "camera", bucketName = "Camera"),
                galleryItem(1, bucketId = "trips", bucketName = "Trips", type = MediaType.VIDEO),
            ),
        )
        val settings = newSettings()
        val viewModel = newViewModel(repository, settings)
        awaitUntil { viewModel.state.value.buckets.size == 2 }

        settings.setFilter(MediaFilter.VIDEOS)
        awaitUntil { viewModel.state.value.buckets.map { it.id } == listOf("trips") }

        settings.setFilter(MediaFilter.IMAGES)
        awaitUntil { viewModel.state.value.buckets.map { it.id } == listOf("camera") }
    }

    @Test
    fun repositoryChangesReloadCountsAndNewBuckets() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(galleryItem(0, bucketId = "camera", bucketName = "Camera")),
        )
        val viewModel = newViewModel(repository)
        awaitUntil { viewModel.state.value.buckets.singleOrNull()?.count == 1 }

        repository.add(galleryItem(1, bucketId = "camera", bucketName = "Camera"))
        repository.add(galleryItem(2, bucketId = "screens", bucketName = "Screenshots"))
        repository.emitChange()
        awaitUntil { viewModel.state.value.buckets.size == 2 }

        assertEquals(
            listOf("camera", "screens"),
            viewModel.state.value.buckets.map { it.id },
        )
        assertEquals(2, viewModel.state.value.buckets.first().count)
    }

    @Test
    fun aDeniedToFullTransitionReloadsTheBuckets() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository(
            listOf(galleryItem(0, bucketId = "camera", bucketName = "Camera")),
        )
        val accessStore = AccessStateStore().apply { update(AccessState.Denied) }
        val viewModel = newViewModel(repository, accessStore = accessStore)
        awaitUntil { viewModel.state.value.buckets.map { it.id } == listOf("camera") }

        repository.add(galleryItem(1, bucketId = "screens", bucketName = "Screenshots"))
        accessStore.update(AccessState.Full)
        awaitUntil { viewModel.state.value.buckets.size == 2 }

        assertEquals(
            listOf("camera", "screens"),
            viewModel.state.value.buckets.map { it.id },
        )
    }

    @Test
    fun partialAccessTracksTheAccessStore() = runTest(main.testDispatcher) {
        val accessStore = AccessStateStore()
        val viewModel = newViewModel(FakeMediaRepository(), accessStore = accessStore)
        awaitUntil { !viewModel.state.value.loading }
        assertFalse(viewModel.state.value.partialAccess)

        accessStore.update(AccessState.Partial)
        awaitUntil { viewModel.state.value.partialAccess }

        accessStore.update(AccessState.Full)
        awaitUntil { !viewModel.state.value.partialAccess }
    }
}
