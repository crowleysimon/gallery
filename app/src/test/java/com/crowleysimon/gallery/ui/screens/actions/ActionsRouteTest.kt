package com.crowleysimon.gallery.ui.screens.actions

import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.actions.ActionsRobot
import com.crowleysimon.gallery.ui.nav.ActionsSource
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActionsRouteTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val actions = ActionsRobot()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    @Test
    fun selectEntersSelectionAndClosesTheMenu() {
        val item = galleryItem(0)
        val selection = SelectionController()
        val viewModel = ActionsViewModel(
            repository = FakeMediaRepository(listOf(item)),
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            selectionController = selection,
            ioDispatcher = main.testDispatcher,
        )
        var closed = 0
        var details = 0

        actions.showRoute(
            source = ActionsSource(listOf(item.uri)),
            onShare = {},
            onDelete = {},
            onDetails = { details++ },
            onClose = { closed++ },
            viewModel = viewModel,
        )
        actions.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.state.value.items.isNotEmpty()
        }

        actions.pressShortcut(6)
        actions.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            closed == 1
        }

        assertEquals(item.uri, selection.pending.value)
        assertEquals(1, closed)
        assertEquals(0, details)
    }

    @Test
    fun slideshowSortAndSettingsHandOffWithoutClosingTheMenuItself() {
        val item = galleryItem(0)
        val viewModel = ActionsViewModel(
            repository = FakeMediaRepository(listOf(item)),
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            selectionController = SelectionController(),
            ioDispatcher = main.testDispatcher,
        )
        var closed = 0
        val slideshows = mutableListOf<String>()
        var sortFilter = 0
        var settings = 0

        actions.showRoute(
            source = ActionsSource(listOf(item.uri)),
            onShare = {},
            onDelete = {},
            onDetails = {},
            onSlideshow = { slideshows += it },
            onSortFilter = { sortFilter++ },
            onSettings = { settings++ },
            onClose = { closed++ },
            viewModel = viewModel,
        )
        actions.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.state.value.items.isNotEmpty()
        }

        actions.pressShortcut(1)
        actions.runOnIdle { assertEquals(listOf(item.uri), slideshows) }

        actions.pressShortcut(7)
        actions.runOnIdle { assertEquals(1, sortFilter) }

        actions.pressShortcut(8)
        actions.runOnIdle {
            assertEquals(1, settings)
            assertEquals(0, closed)
        }
    }

    @Test
    fun detailsHandsOffWithoutClosingTheMenuItself() {
        val item = galleryItem(0)
        val viewModel = ActionsViewModel(
            repository = FakeMediaRepository(listOf(item)),
            favorites = FavoritesRepository(FakeFavoriteDao(), clock),
            selectionController = SelectionController(),
            ioDispatcher = main.testDispatcher,
        )
        var closed = 0
        var details = 0

        actions.showRoute(
            source = ActionsSource(listOf(item.uri)),
            onShare = {},
            onDelete = {},
            onDetails = { details++ },
            onClose = { closed++ },
            viewModel = viewModel,
        )
        actions.waitUntil(5_000L) {
            main.testDispatcher.scheduler.advanceUntilIdle()
            viewModel.state.value.items.isNotEmpty()
        }

        actions.pressShortcut(5)
        actions.runOnIdle { assertEquals(1, details) }

        assertEquals(0, closed)
    }
}
