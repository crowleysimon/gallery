package com.crowleysimon.gallery.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTest {
    @Test
    fun toggleAddsAndRemovesUris() {
        val once = Selection.toggle(emptySet(), "content://a")
        assertEquals(setOf("content://a"), once)
        assertEquals(emptySet<String>(), Selection.toggle(once, "content://a"))
    }

    @Test
    fun allAndNone() {
        val items = listOf(item("content://a"), item("content://b"))
        assertEquals(setOf("content://a", "content://b"), Selection.all(items))
        assertEquals(emptySet<String>(), Selection.none())
    }

    private fun item(uri: String) = MediaItem(
        id = 1,
        uri = uri,
        type = MediaType.IMAGE,
        name = "name",
        sizeBytes = 1,
        width = 1,
        height = 1,
        durationMs = 0,
        takenAtEpochSec = 1,
        addedAtEpochSec = 1,
        bucketId = "bucket",
        bucketName = "Bucket",
        mimeType = "image/jpeg",
    )
}
