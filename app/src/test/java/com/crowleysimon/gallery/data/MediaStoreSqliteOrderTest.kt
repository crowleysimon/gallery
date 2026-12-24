package com.crowleysimon.gallery.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaOrder
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.galleryItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Executes the provider's ORDER BY and keyset predicate in real SQLite. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaStoreSqliteOrderTest {
    private lateinit var database: SQLiteDatabase

    @Before
    fun createDatabase() {
        database = SQLiteDatabase.create(null)
        database.execSQL(
            """CREATE TABLE media (
                _id INTEGER NOT NULL,
                date_added NUMERIC NOT NULL,
                datetaken NUMERIC NOT NULL,
                _display_name TEXT NOT NULL,
                type INTEGER NOT NULL
            )""",
        )
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun namePagesIncludeEveryNonAsciiCaseVariantAndTypeTie() {
        val input = listOf(
            item(9, "é.jpg"),
            item(0, "É.jpg"),
            item(4, "é.jpg", MediaType.VIDEO),
            item(1, "é.jpg", time = 11),
            item(6, "É.jpg", time = 11),
            item(7, "plain.jpg"),
            item(8, "é.jpg"),
            item(2, "é.jpg", MediaType.VIDEO, time = 11),
            item(5, "É.jpg", MediaType.VIDEO, time = 11),
        )

        assertPagedExactly(input, SortOrder.NAME, pageSize = 2)
    }

    @Test
    fun binaryOrderingAlsoMatchesForCharactersSplitByUtf16Ordering() {
        val input = listOf(
            item(0, "\uE000.jpg"),
            item(1, "😀.jpg"),
            item(2, "A.jpg"),
            item(3, "é.jpg"),
            item(4, "É.jpg"),
        )

        assertPagedExactly(input, SortOrder.NAME, pageSize = 1)
    }

    @Test
    fun mixedTypesAndInterleavedIdsAreNotLostAtPageBoundaries() {
        val input = listOf(
            item(9, "same.jpg"),
            item(0, "same.jpg", MediaType.VIDEO),
            item(6, "same.jpg"),
            item(4, "same.jpg", MediaType.VIDEO),
            item(8, "same.jpg"),
        )

        assertPagedExactly(input, SortOrder.NEWEST, pageSize = 2)
        assertPagedExactly(input, SortOrder.OLDEST, pageSize = 2)
    }

    /** Reads each independently sorted source once and takes its global merge. */
    private fun assertPagedExactly(input: List<MediaItem>, sort: SortOrder, pageSize: Int) {
        // Each sort is an independent traversal of exactly the requested rows.
        database.delete("media", null, null)
        input.shuffled(java.util.Random(input.size.toLong())).forEach(::insert)
        val readers = MediaType.entries.map { SourceReader(database, it, sort, pageSize) }
        val comparator = MediaOrder.comparator(sort)
        val actual = ArrayList<MediaItem>()
        while (actual.size <= input.size) {
            val next = readers.mapNotNull { it.peek() }.minWithOrNull(comparator) ?: break
            readers.first { it.peek()?.key() == next.key() }.take()
            actual += next
        }
        assertEquals("Cursor must not repeat pages: ${actual.map { it.key() }}", input.size, actual.size)

        assertEquals(
            "Every SQLite row must occur exactly once across keyset boundaries",
            input.sortedWith(comparator).map { item -> item.key() },
            actual.map { item -> item.key() },
        )
    }

    private class SourceReader(
        private val database: SQLiteDatabase,
        private val source: MediaType,
        private val sort: SortOrder,
        private val pageSize: Int,
    ) {
        private val buffered = ArrayDeque<MediaItem>()
        private var cursor: MediaItem? = null
        private var ended = false

        fun peek(): MediaItem? {
            if (buffered.isEmpty() && !ended) {
                val predicate = cursor?.let { MediaStoreOrder.after(sort, it, source) }
                val typeSelection = "type = ?"
                val selection = predicate?.let { "($typeSelection AND ${it.first})" } ?: typeSelection
                val args = arrayOf(source.ordinal.toString()) + (predicate?.second ?: emptyArray())
                val sql = "SELECT _id, date_added, datetaken, _display_name FROM media " +
                    "WHERE $selection ORDER BY ${MediaStoreOrder.sql(sort)} LIMIT $pageSize"
                val page = database.rawQuery(sql, args).use { result ->
                    buildList {
                        while (result.moveToNext()) {
                            val id = result.getLong(0)
                            val takenMillis = result.getLong(2)
                            val time = if (takenMillis >= 1000) takenMillis / 1000 else result.getLong(1)
                            add(galleryItem((id - 1).toInt(), result.getString(3), time, source))
                        }
                    }
                }
                buffered += page
                cursor = page.lastOrNull() ?: cursor
                ended = page.isEmpty()
            }
            return buffered.firstOrNull()
        }

        fun take() {
            buffered.removeFirst()
        }
    }

    private fun insert(value: MediaItem) {
        database.insertOrThrow(
            "media",
            null,
            ContentValues().apply {
                put("_id", value.id)
                put("date_added", value.timelineAtEpochSec)
                put("datetaken", 0)
                put("_display_name", value.name)
                put("type", value.type.ordinal)
            },
        )
    }

    private fun item(
        id: Int,
        name: String,
        type: MediaType = MediaType.IMAGE,
        time: Long = 1_792_490_400L,
    ) = galleryItem(id, name = name, timelineAtEpochSec = time, type = type)

    private fun MediaItem.key(): Triple<MediaType, Long, String> = Triple(type, id, name)
}
