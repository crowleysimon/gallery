package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    val changes: Flow<Unit>
    fun countResult(query: LibraryQuery): MediaResult<Int>
    fun pageAfter(query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>>
    fun searchResult(text: String, filter: MediaFilter, limit: Int): MediaResult<List<MediaItem>>
    fun bucketsResult(filter: MediaFilter): MediaResult<List<Bucket>>
    fun itemResult(uri: String): MediaResult<MediaItem>
    fun itemsResult(uris: Collection<String>): MediaResult<MediaItems>
}
