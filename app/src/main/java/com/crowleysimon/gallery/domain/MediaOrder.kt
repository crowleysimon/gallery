package com.crowleysimon.gallery.domain

import java.nio.charset.StandardCharsets

object MediaOrder {
    fun comparator(sort: SortOrder): Comparator<MediaItem> = when (sort) {
        SortOrder.NEWEST -> compareByDescending<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
        SortOrder.OLDEST -> compareBy<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
        SortOrder.NAME -> Comparator<MediaItem> { left, right ->
            compareDisplayNames(left.name, right.name)
        }
            .thenByDescending { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
    }
}

/**
 * SQLite's default BINARY collation compares UTF-8 text bytes. Match it rather
 * than LOWER(), whose ASCII-only folding disagrees with Unicode lowercase.
 * Comparing unsigned UTF-8 also agrees for astral characters, unlike UTF-16.
 */
internal fun compareDisplayNames(left: String, right: String): Int {
    val leftBytes = left.toByteArray(StandardCharsets.UTF_8)
    val rightBytes = right.toByteArray(StandardCharsets.UTF_8)
    for (index in 0 until minOf(leftBytes.size, rightBytes.size)) {
        val comparison = (leftBytes[index].toInt() and 0xff)
            .compareTo(rightBytes[index].toInt() and 0xff)
        if (comparison != 0) return comparison
    }
    return leftBytes.size.compareTo(rightBytes.size)
}
