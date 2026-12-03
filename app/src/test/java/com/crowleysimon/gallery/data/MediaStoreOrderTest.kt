package com.crowleysimon.gallery.data

import android.provider.MediaStore
import com.crowleysimon.gallery.domain.SortOrder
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
    fun nameSortsByLowerNameThenNewestThenNumericId() {
        assertEquals(
            "LOWER($name) ASC, $timeline DESC, $id ASC",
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
    fun bucketAggregateUsesTheSameTimelineInMilliseconds() {
        assertEquals(
            "CASE WHEN $dateTaken >= 1000 THEN $dateTaken ELSE $dateAdded * 1000 END",
            MediaStoreOrder.TIMELINE_MILLIS,
        )
    }
}
