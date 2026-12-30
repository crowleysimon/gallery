package com.crowleysimon.gallery.ui.screens.manage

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
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.DeleteRequest
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.*
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.screens.photos.PhotosViewModel
import com.crowleysimon.gallery.ui.screens.viewer.ViewerViewModel
import com.crowleysimon.gallery.ui.nav.AppController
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeleteFlowTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = "content://media/external/images/media/10"

    private fun sender(): IntentSender = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    ).intentSender

    private fun newSettings(): SettingsStore {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
        return SettingsStore(dataStore)
    }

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
    fun approvalEmitsDeletedForThePendingUris() = runTest(main.testDispatcher) {
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val requests = mutableListOf<DeleteRequest>()
        val results = mutableListOf<DeleteResult>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.requests.collect { requests += it }
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.results.collect { results += it }
        }

        coordinator.request(listOf(uri))
        runCurrent()
        assertEquals(listOf(uri), requests.single().uris)

        coordinator.onConsentResult(approved = true)
        runCurrent()

        assertEquals(listOf(uri), (results.single() as DeleteResult.Deleted).uris)
        assertNull(coordinator.pendingUrisForTest())
    }

    @Test
    fun denialEmitsDeniedAndClearsThePendingRequest() = runTest(main.testDispatcher) {
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val results = mutableListOf<DeleteResult>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.results.collect { results += it }
        }

        coordinator.request(listOf(uri))
        coordinator.onConsentResult(approved = false)
        runCurrent()

        assertEquals(listOf(uri), (results.single() as DeleteResult.Denied).uris)
        assertNull(coordinator.pendingUrisForTest())

        // A late duplicate consent result has nothing to act on.
        coordinator.onConsentResult(approved = true)
        runCurrent()
        assertEquals(1, results.size)
    }

    @Test
    fun anEmptyOrUnbuildableRequestFailsWithoutPending() = runTest(main.testDispatcher) {
        val deleter = FakeMediaDeleter(sender())
        val coordinator = DeleteCoordinator(deleter)
        val results = mutableListOf<DeleteResult>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.results.collect { results += it }
        }

        coordinator.request(emptyList())
        runCurrent()
        assertTrue(results.single() is DeleteResult.Failed)
        assertTrue(deleter.requests.isEmpty())

        deleter.sender = null
        coordinator.request(listOf(uri))
        runCurrent()

        assertEquals(2, results.size)
        assertTrue(results.last() is DeleteResult.Failed)
        assertEquals(listOf(uri), (results.last() as DeleteResult.Failed).uris)
        assertNull(coordinator.pendingUrisForTest())
    }

    @Test
    fun aSecondRequestWhileOneIsPendingFailsInsteadOfOverwritingIt() =
        runTest(main.testDispatcher) {
            val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
            val results = mutableListOf<DeleteResult>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                coordinator.results.collect { results += it }
            }

            coordinator.request(listOf(uri))
            coordinator.request(listOf("content://media/external/images/media/11"))
            runCurrent()

            assertTrue(results.single() is DeleteResult.Failed)
            assertEquals(listOf(uri), coordinator.pendingUrisForTest())

            coordinator.onConsentResult(approved = true)
            runCurrent()
            assertEquals(listOf(uri), (results.last() as DeleteResult.Deleted).uris)
        }

    @Test
    fun approvedDeletePrunesSelectionAndRefreshesTheGrid() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository((0 until 4).map { galleryItem(it) })
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = photosViewModel(repository, coordinator)
        awaitUntil { viewModel.state.value.total == 4 }

        val target = repository.all()[1]
        val keep = repository.all()[2]
        viewModel.enterSelection(target.uri)
        viewModel.toggleSelection(keep.uri)
        repository.remove(target.uri)

        coordinator.request(listOf(target.uri))
        coordinator.onConsentResult(approved = true)
        awaitUntil { viewModel.state.value.total == 3 }

        val state = viewModel.state.value
        assertEquals(listOf(keep.uri), state.selectedUris)
        assertTrue(state.selectionMode)
        assertFalse(state.groups.flatMap { it.items }.any { it.uri == target.uri })
    }

    @Test
    fun deletingEverySelectedItemLeavesSelectionMode() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository((0 until 3).map { galleryItem(it) })
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = photosViewModel(repository, coordinator)
        awaitUntil { viewModel.state.value.total == 3 }

        val target = repository.all().first()
        viewModel.enterSelection(target.uri)
        repository.remove(target.uri)

        coordinator.request(listOf(target.uri))
        coordinator.onConsentResult(approved = true)
        awaitUntil { viewModel.state.value.total == 2 }

        assertFalse(viewModel.state.value.selectionMode)
        assertTrue(viewModel.state.value.selectedUris.isEmpty())
    }

    @Test
    fun deniedDeleteKeepsTheItemsAndShowsTheDenialMessage() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository((0 until 3).map { galleryItem(it) })
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val messages = MessageStore()
        val seen = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            messages.messages.collect { seen += it }
        }
        val viewModel = photosViewModel(repository, coordinator, messages)
        awaitUntil { viewModel.state.value.total == 3 }

        coordinator.request(listOf(repository.all().first().uri))
        coordinator.onConsentResult(approved = false)
        awaitUntil { seen.isNotEmpty() }

        assertEquals(listOf(R.string.delete_denied), seen)
        assertEquals(3, viewModel.state.value.total)
    }

    @Test
    fun anUndeletableItemShowsAFailureMessageWithoutCrashing() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository((0 until 3).map { galleryItem(it) })
        val deleter = FakeMediaDeleter(sender = null)
        val coordinator = DeleteCoordinator(deleter)
        val messages = MessageStore()
        val seen = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            messages.messages.collect { seen += it }
        }
        val viewModel = photosViewModel(repository, coordinator, messages)
        awaitUntil { viewModel.state.value.total == 3 }

        coordinator.request(listOf(repository.all().first().uri))
        awaitUntil { seen.isNotEmpty() }

        assertEquals(listOf(R.string.delete_failed), seen)
        assertEquals(3, viewModel.state.value.total)
    }

    @Test
    fun approvedViewerDeleteAdvancesToTheNextItem() = runTest(main.testDispatcher) {
        val repository = FakeMediaRepository((0 until 4).map { galleryItem(it) })
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = viewerViewModel(repository, coordinator)
        val target = repository.page(LibraryQuery(), 1, 1).single()
        val next = repository.page(LibraryQuery(), 2, 1).single()

        viewModel.start(ViewerSource.photos(), target.uri)
        awaitUntil { viewModel.state.value.item?.uri == target.uri }

        repository.remove(target.uri)
        coordinator.request(listOf(target.uri))
        coordinator.onConsentResult(approved = true)

        awaitUntil { viewModel.state.value.item?.uri == next.uri }
        assertEquals(3, viewModel.state.value.count)
    }

    @Test
    fun deletingTheOnlyViewerItemFinishesWithNoItem() = runTest(main.testDispatcher) {
        val only = galleryItem(0)
        val repository = FakeMediaRepository(listOf(only))
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = viewerViewModel(repository, coordinator)

        viewModel.start(ViewerSource.photos(), only.uri)
        awaitUntil { viewModel.state.value.item?.uri == only.uri }

        repository.remove(only.uri)
        coordinator.request(listOf(only.uri))
        coordinator.onConsentResult(approved = true)

        awaitUntil { viewModel.state.value.item == null && !viewModel.state.value.loading }
        assertEquals(0, viewModel.state.value.count)
    }

    @Test
    fun deniedViewerDeleteKeepsTheItemAndShowsTheDenialMessage() = runTest(main.testDispatcher) {
        val items = (0 until 3).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val messages = MessageStore()
        val seen = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            messages.messages.collect { seen += it }
        }
        val viewModel = viewerViewModel(repository, coordinator, messages)
        val target = items[1]

        viewModel.start(ViewerSource.photos(), target.uri)
        awaitUntil { viewModel.state.value.item?.uri == target.uri }

        coordinator.request(listOf(target.uri))
        coordinator.onConsentResult(approved = false)
        awaitUntil { seen.isNotEmpty() }

        assertEquals(listOf(R.string.delete_denied), seen)
        assertEquals(target.uri, viewModel.state.value.item?.uri)
        assertEquals(3, viewModel.state.value.count)
    }

    @Test
    fun aDisposedViewerIgnoresDeleteResultsAndNeverPreparesAPlayer() =
        runTest(main.testDispatcher) {
            val items = (0 until 3).map {
                galleryItem(it, type = MediaType.VIDEO, durationMs = 65_000)
            }
            val repository = FakeMediaRepository(items)
            val factory = FakeVideoPlayerFactory()
            val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
            val messages = MessageStore()
            val seen = mutableListOf<Int>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                messages.messages.collect { seen += it }
            }
            val viewModel = ViewerViewModel(
                repository = repository,
                favorites = FavoritesRepository(FakeFavoriteDao(), clock),
                settings = newSettings(),
                ioDispatcher = main.testDispatcher,
                videoPlayers = factory,
                deleteCoordinator = coordinator,
                messageStore = messages,
            )
            val target = items[1]

            viewModel.start(ViewerSource.photos(), target.uri, autoplayVideo = true)
            awaitUntil { factory.latest != null && !viewModel.state.value.loading }
            advanceUntilIdle()
            val player = factory.latest!!
            val created = factory.createCount
            val plays = player.calls.count { it == "play" }
            assertEquals(1, created)

            viewModel.dispose()

            assertNull(viewModel.state.value.item)
            assertEquals(0, viewModel.state.value.count)
            assertNull(viewModel.currentVideoPlayer.value)
            assertTrue(player.released)

            repository.remove(target.uri)
            coordinator.request(listOf(target.uri))
            coordinator.onConsentResult(approved = true)
            advanceUntilIdle()

            assertEquals(created, factory.createCount)
            assertNull(viewModel.currentVideoPlayer.value)
            assertEquals(plays, player.calls.count { it == "play" })
            assertNull(viewModel.state.value.item)

            // Denied/Failed belong to the origin screen; a disposed viewer must
            // not claim them either.
            coordinator.request(listOf(items[0].uri))
            coordinator.onConsentResult(approved = false)
            advanceUntilIdle()
            assertTrue(seen.isEmpty())

            // A stale direct call cannot resurrect the sequence or a player.
            viewModel.submitDeleteResult(listOf(items[0].uri))
            advanceUntilIdle()
            assertNull(viewModel.state.value.item)
            assertEquals(created, factory.createCount)
        }

    @Test
    fun aPendingDeleteDoesNotCloseTheViewerBeforeItAdvances() = runTest(main.testDispatcher) {
        val items = (0 until 3).map { galleryItem(it) }
        val repository = FakeMediaRepository(items)
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = viewerViewModel(repository, coordinator)

        viewModel.start(ViewerSource.photos(), items[0].uri)
        awaitUntil { !viewModel.state.value.loading }

        // The provider row disappears while the consent dialog still owns the
        // request; the raw change must not close the viewer first.
        coordinator.request(listOf(items[0].uri))
        repository.remove(items[0].uri)
        repository.emitChange()
        advanceUntilIdle()
        assertEquals(items[0].uri, viewModel.state.value.item?.uri)

        coordinator.onConsentResult(approved = true)
        advanceUntilIdle()

        assertEquals(items[1].uri, viewModel.state.value.item?.uri)
        assertEquals(2, viewModel.state.value.count)
    }

    private fun photosViewModel(
        repository: FakeMediaRepository,
        coordinator: DeleteCoordinator,
        messages: MessageStore = MessageStore(),
    ) = PhotosViewModel(
        repository = repository,
        settings = newSettings(),
        accessStore = AccessStateStore(),
        clock = clock,
        ioDispatcher = main.testDispatcher,
        deleteCoordinator = coordinator,
        messageStore = messages,
        selectionController = SelectionController(),
        savedStateHandle = androidx.lifecycle.SavedStateHandle(),
        favorites = FavoritesRepository(FakeFavoriteDao(), clock),
    )

    private fun viewerViewModel(
        repository: FakeMediaRepository,
        coordinator: DeleteCoordinator,
        messages: MessageStore = MessageStore(),
    ) = ViewerViewModel(
        repository = repository,
        favorites = FavoritesRepository(FakeFavoriteDao(), clock),
        settings = newSettings(),
        ioDispatcher = main.testDispatcher,
        videoPlayers = FakeVideoPlayerFactory(),
        deleteCoordinator = coordinator,
        messageStore = messages,
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ViewerDeleteRouteTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.v2
        .createAndroidComposeRule<androidx.activity.ComponentActivity>()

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

    @Test
    fun deletingTheOnlyItemClosesTheViewerRoute() {
        val item = galleryItem(0)
        val repository = FakeMediaRepository(listOf(item))
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = ViewerViewModel(
            repository = repository,
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            settings = newSettings(),
            ioDispatcher = main.testDispatcher,
            videoPlayers = FakeVideoPlayerFactory(),
            deleteCoordinator = coordinator,
            messageStore = MessageStore(),
        )
        var closed = 0

        composeRule.setContent {
            com.crowleysimon.gallery.ui.theme.GalleryTheme {
                com.crowleysimon.gallery.ui.screens.viewer.ViewerRoute(
                    screen = Screen.Viewer(item.uri, ViewerSource.photos()),
                    controller = AppController(Navigator()),
                    onClose = { closed++ },
                    onShare = {},
                    onDelete = {},
                    onDetails = {},
                    viewModel = viewModel,
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.state.value.item != null
        }

        repository.remove(item.uri)
        coordinator.request(listOf(item.uri))
        coordinator.onConsentResult(approved = true)

        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            closed > 0
        }

        assertEquals(1, closed)
    }

    @Test
    fun anExternallyDeletedCurrentItemClosesTheViewerRoute() {
        val item = galleryItem(0)
        val repository = FakeMediaRepository(listOf(item, galleryItem(1)))
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender()))
        val viewModel = ViewerViewModel(
            repository = repository,
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            settings = newSettings(),
            ioDispatcher = main.testDispatcher,
            videoPlayers = FakeVideoPlayerFactory(),
            deleteCoordinator = coordinator,
            messageStore = MessageStore(),
        )
        var closed = 0

        composeRule.setContent {
            com.crowleysimon.gallery.ui.theme.GalleryTheme {
                com.crowleysimon.gallery.ui.screens.viewer.ViewerRoute(
                    screen = Screen.Viewer(item.uri, ViewerSource.photos()),
                    controller = AppController(Navigator()),
                    onClose = { closed++ },
                    onShare = {},
                    onDelete = {},
                    onDetails = {},
                    viewModel = viewModel,
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.state.value.item != null
        }

        // No consent dialog: another app removed the row and MediaStore fired.
        repository.remove(item.uri)
        repository.emitChange()

        composeRule.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            closed > 0
        }

        assertEquals(1, closed)
    }
}
