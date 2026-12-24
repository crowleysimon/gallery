package com.crowleysimon.gallery.data

import android.provider.MediaStore
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder

/** SQL expressions matching [com.crowleysimon.gallery.domain.totalOrder]. */
object MediaStoreOrder {
    private const val TIMELINE_SECONDS =
        "CASE WHEN ${MediaStore.MediaColumns.DATE_TAKEN} >= 1000 THEN " +
            "${MediaStore.MediaColumns.DATE_TAKEN} / 1000 ELSE " +
            "${MediaStore.MediaColumns.DATE_ADDED} END"
    private const val ID = MediaStore.MediaColumns._ID
    private const val NAME = MediaStore.MediaColumns.DISPLAY_NAME

    internal const val TIMELINE_MILLIS =
        "CASE WHEN ${MediaStore.MediaColumns.DATE_TAKEN} >= 1000 THEN " +
            "${MediaStore.MediaColumns.DATE_TAKEN} ELSE " +
            "${MediaStore.MediaColumns.DATE_ADDED} * 1000 END"

    fun sql(sort: SortOrder): String = when (sort) {
        SortOrder.NEWEST -> "$TIMELINE_SECONDS DESC, $ID ASC"
        SortOrder.OLDEST -> "$TIMELINE_SECONDS ASC, $ID ASC"
        SortOrder.NAME -> "LOWER($NAME) ASC, $TIMELINE_SECONDS DESC, $ID ASC"
    }

    /**
     * Every source has a complete cursor, including type. Collections have
     * independent IDs: a cursor on a video must not exclude an image whose
     * other keys tie but whose ID sorts differently.
     */
    fun after(sort: SortOrder, item: MediaItem, source: MediaType): Pair<String, Array<String>> {
        val id = item.id.toString()
        val timeline = item.timelineAtEpochSec.toString()
        val name = item.name.lowercase()
        val idAfter = when {
            // Independent collection IDs cannot be compared with one another.
            item.type.ordinal < source.ordinal -> "AND (1)"
            item.type.ordinal > source.ordinal -> "AND (0)"
            else -> "AND ($ID > ?)"
        }
        val idArgs = if (item.type == source) arrayOf(id) else emptyArray()
        return when (sort) {
            SortOrder.NEWEST ->
                "($TIMELINE_SECONDS < ? OR ($TIMELINE_SECONDS = ? $idAfter))" to
                    (arrayOf(timeline, timeline) + idArgs)
            SortOrder.OLDEST ->
                "($TIMELINE_SECONDS > ? OR ($TIMELINE_SECONDS = ? $idAfter))" to
                    (arrayOf(timeline, timeline) + idArgs)
            SortOrder.NAME ->
                "(LOWER($NAME) > ? OR (LOWER($NAME) = ? AND $TIMELINE_SECONDS < ?) " +
                    "OR (LOWER($NAME) = ? AND $TIMELINE_SECONDS = ? $idAfter))" to
                    (arrayOf(name, name, timeline, name, timeline) + idArgs)
        }
    }
}
