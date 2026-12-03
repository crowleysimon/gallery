package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import kotlinx.coroutines.flow.Flow

/**
 * The single Android-facing media seam. All methods are synchronous: callers
 * own the IO dispatcher. The production implementation's cursor work is covered
 * by the device checklist; repository logic is tested against a deterministic
 * fake.
 *
 * Implementations must return rows in the same order as
 * [com.crowleysimon.gallery.domain.MediaOrder.comparator] for the query's sort,
 * because the repository windows each type independently before merging.
 */
interface MediaStoreSource {
    fun count(type: MediaType, query: LibraryQuery): Int

    fun page(type: MediaType, query: LibraryQuery, offset: Int, limit: Int): List<MediaItem>

    fun search(type: MediaType, text: String, limit: Int): List<MediaItem>

    fun buckets(type: MediaType): List<Bucket>

    fun item(uri: String): MediaItem?

    val changes: Flow<Unit>
}
