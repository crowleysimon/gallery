package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType

/** Typed device boundary. A cursor is the last globally ordered item already returned. */
interface MediaStoreSource {
    val changes: kotlinx.coroutines.flow.Flow<Unit>
    fun count(type: MediaType, query: LibraryQuery): MediaResult<Int>
    fun pageAfter(type: MediaType, query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>>
    fun search(type: MediaType, text: String, limit: Int): MediaResult<List<MediaItem>>
    fun buckets(type: MediaType): MediaResult<List<Bucket>>
    fun item(uri: String): MediaResult<MediaItem>
    fun items(uris: Collection<String>): MediaResult<MediaItems>
}
