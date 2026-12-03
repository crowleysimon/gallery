package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaOrder
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * In-memory [MediaRepository] for view-model and screen tests.
 *
 * Ordering uses the production [MediaOrder] comparator rather than a second
 * implementation, because these tests exercise windowing and grouping on top of
 * a repository that is already covered independently.
 */
class FakeMediaRepository(seed: List<MediaItem> = emptyList()) : MediaRepository {
    private val items = seed.toMutableList()
    private val changeBus = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    override val changes: Flow<Unit> = changeBus

    fun emitChange() {
        changeBus.tryEmit(Unit)
    }

    fun add(item: MediaItem) {
        items += item
    }

    fun remove(uri: String) {
        items.removeAll { it.uri == uri }
    }

    fun all(): List<MediaItem> = items.toList()

    /** Lets bucket tests return an unsorted or synthetic list. */
    var bucketsOverride: ((MediaFilter) -> List<Bucket>)? = null

    override fun count(query: LibraryQuery): Int = matching(query).size

    override fun page(query: LibraryQuery, offset: Int, limit: Int): List<MediaItem> {
        if (limit <= 0) return emptyList()
        return matching(query)
            .sortedWith(MediaOrder.comparator(query.sort))
            .drop(offset.coerceAtLeast(0))
            .take(limit)
    }

    override fun item(uri: String): MediaItem? = items.firstOrNull { it.uri == uri }

    override fun items(uris: List<String>): List<MediaItem> = uris.mapNotNull(::item)

    override fun search(text: String, filter: MediaFilter, limit: Int): List<MediaItem> {
        if (limit <= 0 || text.isBlank()) return emptyList()
        return items
            .filter { it.matches(filter) && it.name.contains(text, ignoreCase = true) }
            .sortedWith(MediaOrder.comparator(SortOrder.NEWEST))
            .take(limit)
    }

    override fun buckets(filter: MediaFilter): List<Bucket> =
        bucketsOverride?.invoke(filter) ?: items.filter { it.matches(filter) }
            .groupBy { it.bucketId to it.bucketName }
            .map { (key, group) ->
                val cover = group.maxByOrNull { it.timelineAtEpochSec }
                Bucket(
                    id = key.first,
                    name = key.second,
                    count = group.size,
                    coverUri = cover?.uri,
                    latestAtEpochSec = cover?.timelineAtEpochSec ?: 0,
                )
            }
            .sortedByDescending { it.latestAtEpochSec }

    private fun matching(query: LibraryQuery): List<MediaItem> =
        items.filter { it.matches(query.filter) && (query.bucketId == null || it.bucketId == query.bucketId) }

    private fun MediaItem.matches(filter: MediaFilter): Boolean = when (filter) {
        MediaFilter.ALL -> true
        MediaFilter.IMAGES -> type == MediaType.IMAGE
        MediaFilter.VIDEOS -> type == MediaType.VIDEO
    }
}

/** 2026-10-20 10:00:00 UTC, the newest item in the default test library. */
const val FIXED_LIBRARY_TIMELINE: Long = 1_792_490_400L

/**
 * A deterministic library item. Index 0 is the newest; each subsequent item is
 * an hour older, so 450 items span several date groups.
 */
fun galleryItem(
    index: Int,
    name: String = "IMG_%04d.jpg".format(index),
    timelineAtEpochSec: Long = FIXED_LIBRARY_TIMELINE - index * 3_600L,
    type: MediaType = MediaType.IMAGE,
    durationMs: Long = 0,
    bucketId: String = "camera",
    bucketName: String = "Camera",
): MediaItem {
    val collection = if (type == MediaType.IMAGE) "images" else "video"
    val id = index + 1L
    return MediaItem(
        id = id,
        uri = "content://media/external/$collection/media/$id",
        type = type,
        name = name,
        sizeBytes = 1_024L * (index + 1),
        width = 1080,
        height = 1440,
        durationMs = durationMs,
        takenAtEpochSec = timelineAtEpochSec,
        addedAtEpochSec = timelineAtEpochSec,
        bucketId = bucketId,
        bucketName = bucketName,
        mimeType = if (type == MediaType.IMAGE) "image/jpeg" else "video/mp4",
    )
}
