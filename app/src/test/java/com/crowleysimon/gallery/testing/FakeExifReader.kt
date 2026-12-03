package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.ExifReader
import com.crowleysimon.gallery.data.ExifSummary

class FakeExifReader(
    var summary: ExifSummary? = null,
    private val byUri: Map<String, ExifSummary?> = emptyMap(),
) : ExifReader {
    val requested = mutableListOf<String>()

    override suspend fun read(uri: String): ExifSummary? {
        requested += uri
        return if (byUri.containsKey(uri)) byUri[uri] else summary
    }
}
