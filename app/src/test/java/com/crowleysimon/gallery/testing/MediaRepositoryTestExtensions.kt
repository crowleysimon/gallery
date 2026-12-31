package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem

/** Test fixtures only: turns explicit provider results into convenient assertions. */
fun <T> MediaResult<T>.found(): T = when (this) {
    is MediaResult.Found -> value
    else -> error("Expected Found, was $this")
}

fun MediaRepository.page(query: LibraryQuery, offset: Int, limit: Int): List<MediaItem> {
    if (limit <= 0) return emptyList()
    val items = mutableListOf<MediaItem>()
    var cursor: MediaItem? = null
    while (items.size < offset + limit) {
        val page = pageAfter(query, cursor, minOf(200, offset + limit - items.size)).found()
        if (page.isEmpty()) break
        items += page
        cursor = page.last()
    }
    return items.drop(offset).take(limit)
}

fun MediaRepository.count(query: LibraryQuery): Int = countResult(query).found()
fun MediaRepository.item(uri: String): MediaItem? = when (val result = itemResult(uri)) {
    is MediaResult.Found -> result.value
    MediaResult.ConfirmedMissing -> null
    is MediaResult.Unavailable -> throw result.cause ?: IllegalStateException(uri)
}
fun MediaRepository.items(uris: Collection<String>): List<MediaItem> = itemsResult(uris).found().items
fun MediaRepository.search(text: String, filter: MediaFilter, limit: Int): List<MediaItem> =
    searchResult(text, filter, limit).found()
fun MediaRepository.buckets(filter: MediaFilter): List<Bucket> = bucketsResult(filter).found()
