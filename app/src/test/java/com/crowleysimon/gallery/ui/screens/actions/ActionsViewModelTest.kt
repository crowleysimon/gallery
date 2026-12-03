package com.crowleysimon.gallery.ui.screens.actions

import com.crowleysimon.gallery.data.FavoritesRepository
import com.crowleysimon.gallery.data.SelectionController
import com.crowleysimon.gallery.testing.FakeFavoriteDao
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActionsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    private fun TestScope.awaitUntil(
        message: String = "actions did not settle",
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

    private fun newViewModel(
        repository: FakeMediaRepository,
        favorites: FavoritesRepository = FavoritesRepository(FakeFavoriteDao(), clock),
        selection: SelectionController = SelectionController(),
    ) = ActionsViewModel(
        repository = repository,
        favorites = favorites,
        selectionController = selection,
        ioDispatcher = main.testDispatcher,
    )

    @Test
    fun startLoadsTheItemsAndTheirFavoriteState() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val favorites = FavoritesRepository(
            FakeFavoriteDao(listOf(com.crowleysimon.gallery.data.FavoriteEntity(item.uri, 1))),
            clock,
        )
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), favorites)

        viewModel.start(listOf(item.uri))
        awaitUntil { !viewModel.state.value.loading }

        assertEquals(listOf(item), viewModel.state.value.items)
        assertTrue(viewModel.state.value.favorite)
    }

    @Test
    fun toggleFavoriteFlipsTheRepositoryAndTheState() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val dao = FakeFavoriteDao()
        val favorites = FavoritesRepository(dao, clock)
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), favorites)
        viewModel.start(listOf(item.uri))
        awaitUntil { !viewModel.state.value.loading }

        viewModel.toggleFavorite()
        awaitUntil { viewModel.state.value.favorite }
        assertTrue(dao.contains(item.uri))

        viewModel.toggleFavorite()
        awaitUntil { !viewModel.state.value.favorite }
        assertFalse(dao.contains(item.uri))
    }

    @Test
    fun selectAsksTheGridToEnterSelection() = runTest(main.testDispatcher) {
        val item = galleryItem(0)
        val selection = SelectionController()
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), selection = selection)
        viewModel.start(listOf(item.uri))
        awaitUntil { !viewModel.state.value.loading }

        viewModel.select(item.uri)

        assertEquals(item.uri, selection.pending.value)
    }

    @Test
    fun anEmptySourceFinishesLoadingWithNoItems() = runTest(main.testDispatcher) {
        val viewModel = newViewModel(FakeMediaRepository())

        viewModel.start(emptyList())
        awaitUntil { !viewModel.state.value.loading }

        assertTrue(viewModel.state.value.items.isEmpty())
        assertFalse(viewModel.state.value.favorite)
    }
}
