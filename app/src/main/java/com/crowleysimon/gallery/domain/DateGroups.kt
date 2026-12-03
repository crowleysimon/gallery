package com.crowleysimon.gallery.domain

import java.time.Clock
import java.time.Instant

object DateGroups {
    fun label(epochSec: Long, clock: Clock): DateGroupLabel {
        val zone = clock.zone
        val date = Instant.ofEpochSecond(epochSec).atZone(zone).toLocalDate()
        val today = Instant.now(clock).atZone(zone).toLocalDate()
        return when {
            date == today -> DateGroupLabel.Today
            date == today.minusDays(1) -> DateGroupLabel.Yesterday
            date.year == today.year -> DateGroupLabel.Month(date.month)
            else -> DateGroupLabel.MonthYear(date.month, date.year)
        }
    }

    fun group(items: List<MediaItem>, sort: SortOrder, clock: Clock): List<GalleryGroup> =
        groupBy(items, sort, clock, MediaItem::timelineAtEpochSec)

    fun groupBy(
        items: List<MediaItem>,
        sort: SortOrder,
        clock: Clock,
        timestampOf: (MediaItem) -> Long,
    ): List<GalleryGroup> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedWith(MediaOrder.comparator(sort))
        if (sort == SortOrder.NAME) return listOf(GalleryGroup(title = null, items = sorted))
        return groupInOrder(sorted, clock, timestampOf)
    }

    /**
     * Groups by [timestampOf] without re-sorting, so Favorites can keep the
     * `addedAt`-descending order it was resolved in while still labelling the
     * groups by the date each item was favorited. Input order is preserved both
     * between groups and inside them.
     */
    fun groupInOrder(
        items: List<MediaItem>,
        clock: Clock,
        timestampOf: (MediaItem) -> Long,
    ): List<GalleryGroup> {
        if (items.isEmpty()) return emptyList()
        val groups = LinkedHashMap<DateGroupLabel, MutableList<MediaItem>>()
        items.forEach { item ->
            val label = label(timestampOf(item), clock)
            groups.getOrPut(label) { mutableListOf() }.add(item)
        }
        return groups.map { (title, groupItems) -> GalleryGroup(title, groupItems) }
    }
}
