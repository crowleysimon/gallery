package com.crowleysimon.gallery.domain

import java.time.Clock
import java.time.Instant
import java.time.Month
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateGroupsTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    @Test
    fun groupsByTodayYesterdayMonthAndYearLabels() {
        val items = listOf(
            item("today", "2026-10-20T10:00:00Z"),
            item("yesterday", "2026-10-19T10:00:00Z"),
            item("month", "2026-09-15T10:00:00Z"),
            item("year", "2025-10-16T10:00:00Z"),
        )

        val groups = DateGroups.group(items, SortOrder.NEWEST, clock)

        assertEquals(
            listOf(
                DateGroupLabel.Today,
                DateGroupLabel.Yesterday,
                DateGroupLabel.Month(Month.SEPTEMBER),
                DateGroupLabel.MonthYear(Month.OCTOBER, 2025),
            ),
            groups.map { it.title },
        )
        assertEquals(listOf("today"), groups[0].items.map { it.name })
        assertEquals(listOf("year"), groups[3].items.map { it.name })
    }

    @Test
    fun itemsInTheSameMonthShareOneGroup() {
        val items = listOf(
            item("mid", "2026-09-15T10:00:00Z"),
            item("early", "2026-09-01T10:00:00Z"),
        )

        val groups = DateGroups.group(items, SortOrder.NEWEST, clock)

        assertEquals(DateGroupLabel.Month(Month.SEPTEMBER), groups.single().title)
        assertEquals(listOf("mid", "early"), groups.single().items.map { it.name })
    }

    @Test
    fun groupByUsesTheSuppliedFavoriteTimestamp() {
        val items = listOf(item("old-photo", "2020-01-01T10:00:00Z"))
        val groups = DateGroups.groupBy(items, SortOrder.NEWEST, clock) {
            Instant.parse("2026-10-19T10:00:00Z").epochSecond
        }

        assertEquals(DateGroupLabel.Yesterday, groups.single().title)
    }

    @Test
    fun groupInOrderPreservesInputOrderAndGroupsByTheSuppliedTimestamp() {
        val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
        val items = listOf(
            // Media timestamps deliberately disagree with the favorited dates:
            // groupInOrder must not re-sort by the media timeline.
            item("today-a", "2020-01-01T10:00:00Z"),
            item("yesterday", "2026-10-20T10:00:00Z"),
            item("today-b", "2018-01-01T10:00:00Z"),
            item("last-year", "2019-01-01T10:00:00Z"),
        )
        val favoritedAt = mapOf(
            "today-a" to "2026-10-20T09:00:00Z",
            "yesterday" to "2026-10-19T09:00:00Z",
            "today-b" to "2026-10-20T08:00:00Z",
            "last-year" to "2025-10-16T09:00:00Z",
        )

        val groups = DateGroups.groupInOrder(items, clock) {
            Instant.parse(favoritedAt.getValue(it.name)).epochSecond
        }

        assertEquals(
            listOf(
                DateGroupLabel.Today,
                DateGroupLabel.Yesterday,
                DateGroupLabel.MonthYear(Month.OCTOBER, 2025),
            ),
            groups.map { it.title },
        )
        assertEquals(listOf("today-a", "today-b"), groups[0].items.map { it.name })
        assertEquals(listOf("yesterday"), groups[1].items.map { it.name })
        assertEquals(listOf("last-year"), groups[2].items.map { it.name })
    }

    @Test
    fun groupInOrderOfAnEmptyListIsEmpty() {
        assertEquals(emptyList<GalleryGroup>(), DateGroups.groupInOrder(emptyList(), clock) { 0 })
    }

    @Test
    fun nameSortIsOneUnlabelledGroup() {
        val items = listOf(
            item("zebra", "2026-10-20T10:00:00Z"),
            item("apple", "2026-10-19T10:00:00Z"),
        )

        val groups = DateGroups.group(items, SortOrder.NAME, clock)

        assertNull(groups.single().title)
        assertEquals(listOf("apple", "zebra"), groups.single().items.map { it.name })
    }

    @Test
    fun labelBoundariesUseTheClockZone() {
        assertEquals(
            DateGroupLabel.Today,
            DateGroups.label(Instant.parse("2026-10-20T00:00:00Z").epochSecond, clock),
        )
        assertEquals(
            DateGroupLabel.Yesterday,
            DateGroups.label(Instant.parse("2026-10-19T23:59:59Z").epochSecond, clock),
        )
        assertEquals(
            DateGroupLabel.Month(Month.JANUARY),
            DateGroups.label(Instant.parse("2026-01-01T00:00:00Z").epochSecond, clock),
        )
        assertEquals(
            DateGroupLabel.MonthYear(Month.DECEMBER, 2025),
            DateGroups.label(Instant.parse("2025-12-31T00:00:00Z").epochSecond, clock),
        )
    }

    private fun item(name: String, instant: String): MediaItem = MediaItem(
        id = name.hashCode().toLong(),
        uri = "content://media/$name",
        type = MediaType.IMAGE,
        name = name,
        sizeBytes = 1,
        width = 1,
        height = 1,
        durationMs = 0,
        takenAtEpochSec = Instant.parse(instant).epochSecond,
        addedAtEpochSec = 0,
        bucketId = "bucket",
        bucketName = "Bucket",
        mimeType = "image/jpeg",
    )
}
