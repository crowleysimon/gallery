package com.crowleysimon.gallery.data

import android.provider.MediaStore
import com.crowleysimon.gallery.domain.SortOrder

/**
 * MediaStore sort expressions that mirror the repository's Kotlin ordering.
 *
 * The timeline is whole seconds: a capture date is stored in milliseconds and
 * is only trusted when it looks like one (`>= 1000`), otherwise the row uses
 * its added-at seconds. That is exactly [com.crowleysimon.gallery.domain.MediaItem.timelineAtEpochSec].
 * Ties break on the numeric id; the type tiebreak happens after the
 * per-collection windows are merged, so it does not belong in this SQL.
 *
 * Every column reference comes from [MediaStore.MediaColumns] so a renamed or
 * misspelled literal cannot silently reach the query.
 */
object MediaStoreOrder {
    private const val TIMELINE_SECONDS =
        "CASE WHEN ${MediaStore.MediaColumns.DATE_TAKEN} >= 1000 THEN " +
            "${MediaStore.MediaColumns.DATE_TAKEN} / 1000 ELSE " +
            "${MediaStore.MediaColumns.DATE_ADDED} END"
    private const val ID = MediaStore.MediaColumns._ID
    private const val NAME = MediaStore.MediaColumns.DISPLAY_NAME

    /**
     * The same timeline in milliseconds, for aggregates that keep millisecond
     * precision and divide once after reading (bucket `latest`).
     */
    internal const val TIMELINE_MILLIS =
        "CASE WHEN ${MediaStore.MediaColumns.DATE_TAKEN} >= 1000 THEN " +
            "${MediaStore.MediaColumns.DATE_TAKEN} ELSE " +
            "${MediaStore.MediaColumns.DATE_ADDED} * 1000 END"

    fun sql(sort: SortOrder): String = when (sort) {
        SortOrder.NEWEST -> "$TIMELINE_SECONDS DESC, $ID ASC"
        SortOrder.OLDEST -> "$TIMELINE_SECONDS ASC, $ID ASC"
        SortOrder.NAME -> "LOWER($NAME) ASC, $TIMELINE_SECONDS DESC, $ID ASC"
    }
}
