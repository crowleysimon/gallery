package com.crowleysimon.gallery.domain

object MediaOrder {
    fun comparator(sort: SortOrder): Comparator<MediaItem> = when (sort) {
        SortOrder.NEWEST -> compareByDescending<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
        SortOrder.OLDEST -> compareBy<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
        SortOrder.NAME -> compareBy<MediaItem> { it.name.lowercase() }
            .thenByDescending { it.timelineAtEpochSec }
            .thenBy { it.type.ordinal }
            .thenBy { it.id }
    }
}
