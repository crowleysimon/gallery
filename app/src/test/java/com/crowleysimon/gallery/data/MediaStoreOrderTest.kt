package com.crowleysimon.gallery.data

import android.provider.MediaStore
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.galleryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreOrderTest {
    private val dateTaken = MediaStore.MediaColumns.DATE_TAKEN
    private val dateAdded = MediaStore.MediaColumns.DATE_ADDED
    private val id = MediaStore.MediaColumns._ID
    private val name = MediaStore.MediaColumns.DISPLAY_NAME

    private val timeline =
        "CASE WHEN $dateTaken >= 1000 THEN $dateTaken / 1000 ELSE $dateAdded END"

    @Test
    fun frameworkColumnNamesAreTheRealMediaStoreColumns() {
        assertEquals("datetaken", dateTaken)
        assertEquals("_display_name", name)
        assertEquals("date_added", dateAdded)
        assertEquals("_id", id)
    }

    @Test
    fun newestSortsByWholeSecondsThenNumericId() {
        assertEquals("$timeline DESC, $id ASC", MediaStoreOrder.sql(SortOrder.NEWEST))
    }

    @Test
    fun oldestSortsByWholeSecondsThenNumericId() {
        assertEquals("$timeline ASC, $id ASC", MediaStoreOrder.sql(SortOrder.OLDEST))
    }

    @Test
    fun nameSortsByRawUtf8NameThenNewestThenNumericId() {
        assertEquals(
            "$name COLLATE BINARY ASC, $timeline DESC, $id ASC",
            MediaStoreOrder.sql(SortOrder.NAME),
        )
    }

    @Test
    fun everySortUsesTheSecondsTimelineAndIdTiebreak() {
        SortOrder.entries.forEach { sort ->
            val sql = MediaStoreOrder.sql(sort)
            assertTrue("$sort must use the seconds timeline", sql.contains("$dateTaken / 1000"))
            assertTrue("$sort must order by numeric id", sql.endsWith("$id ASC"))
            assertFalse("$sort must not order by millisecond COALESCE", sql.contains("COALESCE"))
        }
    }

    @Test
    fun aCursorFromAnotherTypeStillProducesValidDirectionalPredicates() {
        for (sort in SortOrder.entries) {
            val cursor = galleryItem(4, type = MediaType.VIDEO)
            // Global ordering is IMAGE before VIDEO at equal primary keys.
            // An image cursor therefore includes tied videos, and vice versa.
            val (earlierTypeSql, earlierTypeArgs) = MediaStoreOrder.after(
                sort,
                galleryItem(4, type = MediaType.IMAGE),
                MediaType.VIDEO,
            )
            assertFalse(earlierTypeSql.contains("AND )"))
            assertFalse(earlierTypeSql.contains("AND 0"))
            assertFalse(earlierTypeSql.contains("_id >"))
            assertTrue("$sort SQL=$earlierTypeSql", earlierTypeSql.contains("AND (1)"))
            assertEquals(if (sort == SortOrder.NAME) 5 else 2, earlierTypeArgs.size)

            val (laterTypeSql, laterTypeArgs) = MediaStoreOrder.after(
                sort,
                cursor,
                MediaType.IMAGE,
            )
            assertTrue(laterTypeSql.contains("AND (0)"))
            assertEquals(if (sort == SortOrder.NAME) 5 else 2, laterTypeArgs.size)

            val (sameTypeSql, sameTypeArgs) = MediaStoreOrder.after(sort, cursor, MediaType.VIDEO)
            assertTrue(sameTypeSql.contains("CAST($id AS INTEGER) > CAST(? AS INTEGER)"))
            assertEquals(if (sort == SortOrder.NAME) 6 else 3, sameTypeArgs.size)
        }
    }

    @Test
    fun bucketAggregateUsesTheSameTimelineInMilliseconds() {
        assertEquals(
            "CASE WHEN $dateTaken >= 1000 THEN $dateTaken ELSE $dateAdded * 1000 END",
            MediaStoreOrder.TIMELINE_MILLIS,
        )
    }
}
