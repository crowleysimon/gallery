package com.crowleysimon.gallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaOrderTest {
    @Test
    fun newestUsesTakenAtAndFallsBackToAddedAt() {
        val taken = item("taken", taken = 200, added = 100)
        val addedOnly = item("added", taken = 0, added = 300)
        val older = item("older", taken = 50, added = 0)

        val sorted = listOf(taken, addedOnly, older).sortedWith(MediaOrder.comparator(SortOrder.NEWEST))

        assertEquals(listOf("added", "taken", "older"), sorted.map { it.name })
    }

    @Test
    fun oldestReversesTheTimelineOrder() {
        val sorted = listOf(
            item("new", taken = 200, added = 0),
            item("old", taken = 100, added = 0),
        ).sortedWith(MediaOrder.comparator(SortOrder.OLDEST))

        assertEquals(listOf("old", "new"), sorted.map { it.name })
    }

    @Test
    fun nameSortUsesBinaryUtf8OrderingAndFallsBackToDateDescending() {
        val sorted = listOf(
            item("éveget.jpg", taken = 1, added = 0, uri = "content://e"),
            item("Zebra", taken = 1, added = 0, uri = "content://z"),
            item("apple", taken = 1, added = 0, uri = "content://a"),
            item("Éveget.jpg", taken = 1, added = 0, uri = "content://ec"),
            item("Apple", taken = 1, added = 0, uri = "content://c"),
            item("Apple", taken = 2, added = 0, uri = "content://b"),
        ).sortedWith(MediaOrder.comparator(SortOrder.NAME))

        assertEquals(
            listOf("Apple", "Apple", "Zebra", "apple", "Éveget.jpg", "éveget.jpg"),
            sorted.map { it.name },
        )
        assertEquals(
            listOf("content://b", "content://c"),
            sorted.take(2).map { it.uri },
        )
    }

    @Test
    fun newestSameSecondTiesUseTypeThenNumericId() {
        val sorted = listOf(
            item("video", taken = 500, added = 0, id = 1, type = MediaType.VIDEO),
            item("image-ten", taken = 500, added = 0, id = 10),
            item("image-two", taken = 500, added = 0, id = 2),
        ).sortedWith(MediaOrder.comparator(SortOrder.NEWEST))

        assertEquals(listOf(2L, 10L, 1L), sorted.map { it.id })
    }

    @Test
    fun oldestSameSecondTiesUseTypeThenNumericId() {
        val sorted = listOf(
            item("video", taken = 500, added = 0, id = 1, type = MediaType.VIDEO),
            item("image-ten", taken = 500, added = 0, id = 10),
            item("image-two", taken = 500, added = 0, id = 2),
        ).sortedWith(MediaOrder.comparator(SortOrder.OLDEST))

        assertEquals(listOf(2L, 10L, 1L), sorted.map { it.id })
    }

    @Test
    fun nameSortSameSecondTiesUseTypeThenNumericId() {
        val sorted = listOf(
            item(
                "same",
                taken = 500,
                added = 0,
                uri = "content://z/1",
                id = 1,
                type = MediaType.VIDEO,
            ),
            item("same", taken = 500, added = 0, uri = "content://z/10", id = 10),
            item("same", taken = 500, added = 0, uri = "content://z/2", id = 2),
            item("same", taken = 100, added = 0, uri = "content://z/9", id = 9),
        ).sortedWith(MediaOrder.comparator(SortOrder.NAME))

        assertEquals(listOf(2L, 10L, 1L, 9L), sorted.map { it.id })
    }

    private fun item(
        name: String,
        taken: Long,
        added: Long,
        uri: String = "content://$name",
        id: Long = 1,
        type: MediaType = MediaType.IMAGE,
    ): MediaItem = MediaItem(
        id = id,
        uri = uri,
        type = type,
        name = name,
        sizeBytes = 1,
        width = 1,
        height = 1,
        durationMs = 0,
        takenAtEpochSec = taken,
        addedAtEpochSec = added,
        bucketId = "bucket",
        bucketName = "Bucket",
        mimeType = "image/jpeg",
    )
}
