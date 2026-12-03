package com.crowleysimon.gallery.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
class FavoriteDaoTest {
    private lateinit var database: GalleryDatabase
    private lateinit var dao: FavoriteDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            GalleryDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.favoriteDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun roundTripAndDescendingOrder() = runTest {
        dao.upsert(FavoriteEntity("content://a", 100))
        dao.upsert(FavoriteEntity("content://b", 300))
        dao.upsert(FavoriteEntity("content://c", 200))

        assertEquals(
            listOf("content://b", "content://c", "content://a"),
            dao.observeAll().first().map { it.uri },
        )
        assertEquals(3, dao.count())
        assertTrue(dao.contains("content://a"))
    }

    @Test
    fun deleteAndPruneRemoveOnlyTheNamedRows() = runTest {
        dao.upsert(FavoriteEntity("content://a", 1))
        dao.upsert(FavoriteEntity("content://b", 2))

        dao.delete("content://a")
        assertFalse(dao.contains("content://a"))
        assertTrue(dao.contains("content://b"))

        dao.upsert(FavoriteEntity("content://a", 3))
        dao.prune(listOf("content://b"))
        assertEquals(listOf("content://b"), dao.observeAll().first().map { it.uri })
    }

    @Test
    fun targetedRemoveDeletesOnlyTheNamedRows() = runTest {
        dao.upsert(FavoriteEntity("content://a", 1))
        dao.upsert(FavoriteEntity("content://b", 2))
        dao.upsert(FavoriteEntity("content://c", 3))

        dao.remove(listOf("content://a", "content://c"))

        assertEquals(listOf("content://b"), dao.observeAll().first().map { it.uri })
    }

    @Test
    fun targetedRemoveOfAnEmptyListChangesNothing() = runTest {
        dao.upsert(FavoriteEntity("content://a", 1))

        dao.remove(emptyList())

        assertEquals(listOf("content://a"), dao.observeAll().first().map { it.uri })
    }
}
