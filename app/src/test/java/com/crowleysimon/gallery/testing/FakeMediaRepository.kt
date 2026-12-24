package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.MediaItems
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaOrder
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** In-memory repository with the production ordering and explicit outcomes. */
class FakeMediaRepository(seed: List<MediaItem> = emptyList()) : MediaRepository {
    private val items = seed.toMutableList()
    private val changeBus = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    override val changes: Flow<Unit> = changeBus
    var unavailable: Boolean = false
    var unavailableUris: Set<String> = emptySet()
    var bucketsOverride: ((MediaFilter) -> List<Bucket>)? = null
    val keysetPageSizes = mutableListOf<Int>()
    val batchRequests = mutableListOf<List<String>>()
    val allCountRequests = Channel<LibraryQuery>(Channel.UNLIMITED)
    var blockAllCount = false
    val allowAllCount = CountDownLatch(1)

    fun emitChange() { changeBus.tryEmit(Unit) }
    fun add(item: MediaItem) { items += item }
    fun remove(uri: String) { items.removeAll { it.uri == uri } }
    fun all(): List<MediaItem> = items.toList()

    override fun countResult(query: LibraryQuery): MediaResult<Int> {
        if (blockAllCount && query.filter == MediaFilter.ALL) {
            allCountRequests.trySend(query)
            check(allowAllCount.await(5, TimeUnit.SECONDS)) { "All count was not released" }
        }
        if (unavailable) return MediaResult.Unavailable(IllegalStateException("count failed"))
        return MediaResult.Found(matching(query).size)
    }

    override fun pageAfter(query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>> {
        if (unavailable) return MediaResult.Unavailable(IllegalStateException("page failed"))
        val comparator = MediaOrder.comparator(query.sort)
        val all = matching(query).sortedWith(comparator)
        val remaining = if (after == null) all else all.filter { comparator.compare(after, it) < 0 }
        keysetPageSizes += limit
        return MediaResult.Found(remaining.take(limit.coerceAtLeast(0)))
    }

    override fun itemResult(uri: String): MediaResult<MediaItem> =
        if (unavailable || uri in unavailableUris) MediaResult.Unavailable(IllegalStateException(uri))
        else items.firstOrNull { it.uri == uri }?.let { MediaResult.Found(it) } ?: MediaResult.ConfirmedMissing

    override fun itemsResult(uris: Collection<String>): MediaResult<MediaItems> {
        if (uris.isEmpty()) return MediaResult.Found(MediaItems(emptyList()))
        if (unavailable || uris.any { it in unavailableUris }) {
            return MediaResult.Unavailable(IllegalStateException("batch failed"))
        }
        batchRequests += uris.toList()
        val found = uris.mapNotNull { uri -> items.firstOrNull { it.uri == uri } }
        val foundUris = found.mapTo(mutableSetOf()) { it.uri }
        return MediaResult.Found(MediaItems(found, uris.filterNot { it in foundUris }.toSet()))
    }

    override fun searchResult(text: String, filter: MediaFilter, limit: Int): MediaResult<List<MediaItem>> {
        if (unavailable) return MediaResult.Unavailable(IllegalStateException("search failed"))
        if (limit <= 0 || text.isBlank()) return MediaResult.Found(emptyList())
        return MediaResult.Found(
            items.filter { it.matches(filter) && it.name.contains(text, ignoreCase = true) }
                .sortedWith(MediaOrder.comparator(SortOrder.NEWEST)).take(limit),
        )
    }

    override fun bucketsResult(filter: MediaFilter): MediaResult<List<Bucket>> {
        if (unavailable) return MediaResult.Unavailable(IllegalStateException("buckets failed"))
        bucketsOverride?.let { return MediaResult.Found(it(filter)) }
        return MediaResult.Found(
            items.filter { it.matches(filter) }
                .groupBy { it.bucketId to it.bucketName }.map { (key, group) ->
                    val cover = group.maxByOrNull { it.timelineAtEpochSec }
                    Bucket(key.first, key.second, group.size, cover?.uri, cover?.timelineAtEpochSec ?: 0)
                }.sortedByDescending { it.latestAtEpochSec },
        )
    }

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
        id = id, uri = "content://media/external/$collection/media/$id", type = type, name = name,
        sizeBytes = 1_024L * (index + 1), width = 1080, height = 1440, durationMs = durationMs,
        takenAtEpochSec = timelineAtEpochSec, addedAtEpochSec = timelineAtEpochSec,
        bucketId = bucketId, bucketName = bucketName,
        mimeType = if (type == MediaType.VIDEO) "video/mp4" else "image/jpeg",
    )
}
