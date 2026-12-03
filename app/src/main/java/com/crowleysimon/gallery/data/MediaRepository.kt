package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import kotlinx.coroutines.flow.Flow

/**
 * Windowed read access to the device library. Methods are synchronous so that
 * ViewModels can choose their IO dispatcher and tests stay deterministic.
 */
interface MediaRepository {
    fun count(query: LibraryQuery): Int

    fun page(query: LibraryQuery, offset: Int, limit: Int): List<MediaItem>

    fun item(uri: String): MediaItem?

    fun items(uris: List<String>): List<MediaItem>

    fun search(text: String, filter: MediaFilter, limit: Int): List<MediaItem>

    fun buckets(filter: MediaFilter): List<Bucket>

    val changes: Flow<Unit>
}
