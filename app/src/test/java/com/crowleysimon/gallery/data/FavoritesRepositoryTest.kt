package com.crowleysimon.gallery.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritesRepositoryTest {
    private lateinit var database: GalleryDatabase
    private lateinit var repository: FavoritesRepository
    private val clock = Clock.fixed(Instant.ofEpochSecond(1_000), ZoneOffset.UTC)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            GalleryDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = FavoritesRepository(database.favoriteDao(), clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun toggleInsertsWithTheInjectedClockThenRemoves() = runTest {
        repository.toggle("content://a")
        assertTrue(repository.isFavorite("content://a"))
        assertEquals(listOf(FavoriteEntity("content://a", 1_000)), repository.favorites.first())

        repository.toggle("content://a")
        assertFalse(repository.isFavorite("content://a"))
        assertEquals(emptyList<FavoriteEntity>(), repository.favorites.first())
    }
}
