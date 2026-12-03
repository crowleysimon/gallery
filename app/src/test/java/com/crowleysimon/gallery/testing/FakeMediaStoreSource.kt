package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.MediaStoreSource
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Deterministic in-memory source. Its per-type ordering is implemented
 * independently of [com.crowleysimon.gallery.domain.MediaOrder] so it mirrors
 * what the Android source asks MediaStore for: whole-second timeline, then
 * numeric id (type is implicit because each collection is queried separately).
 * NAME puts the lowercased name first and the newest timeline second.
 * Repository windowing tests fail if either side drifts.
 *
 * The library is a copy-on-write list: production reads it from `Dispatchers.IO`
 * while flow tests mutate it from the test/UI thread, and an iteration must
 * never see a concurrent structural edit.
 */
class FakeMediaStoreSource(seed: List<MediaItem> = emptyList()) : MediaStoreSource {
    private val items = CopyOnWriteArrayList(seed)
    private val changeBus = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    override val changes: Flow<Unit> = changeBus

    fun emitChange() {
        changeBus.tryEmit(Unit)
    }

    fun emitChanges(count: Int) {
        repeat(count) { emitChange() }
    }

    /**
     * Test-only library mutation. The real source sees these changes through
     * MediaStore's ContentObserver; emitting here is the same contract so
     * repositories refresh exactly as they do after a real delete or import.
     */
    fun add(item: MediaItem) {
        items += item
        emitChange()
    }

    fun addAll(newItems: List<MediaItem>) {
        items += newItems
        emitChange()
    }

    fun remove(uri: String) {
        items.removeAll { it.uri == uri }
        emitChange()
    }

    /** Replaces the whole library without notifying; used before a test starts. */
    @Synchronized
    fun seed(newItems: List<MediaItem>) {
        items.clear()
        items += newItems
    }

    fun all(): List<MediaItem> = items.toList()

    override fun count(type: MediaType, query: LibraryQuery): Int =
        items.count { it.type == type && it.inBucket(query.bucketId) }

    override fun page(
        type: MediaType,
        query: LibraryQuery,
        offset: Int,
        limit: Int,
    ): List<MediaItem> {
        if (limit <= 0) return emptyList()
        return items
            .filter { it.type == type && it.inBucket(query.bucketId) }
            .sortedWith(sourceComparator(query.sort))
            .drop(offset.coerceAtLeast(0))
            .take(limit)
    }

    override fun search(type: MediaType, text: String, limit: Int): List<MediaItem> {
        if (limit <= 0) return emptyList()
        return items
            .filter { it.type == type && it.name.contains(text, ignoreCase = true) }
            .sortedWith(sourceComparator(SortOrder.NEWEST))
            .take(limit)
    }

    override fun buckets(type: MediaType): List<Bucket> =
        items.filter { it.type == type }
            .groupBy { it.bucketId to it.bucketName }
            .map { (key, group) ->
                val cover = group.maxByOrNull { it.id }
                Bucket(
                    id = key.first,
                    name = key.second,
                    count = group.size,
                    coverUri = cover?.uri,
                    latestAtEpochSec = group.maxOfOrNull { it.timelineAtEpochSec } ?: 0,
                )
            }

    override fun item(uri: String): MediaItem? = items.firstOrNull { it.uri == uri }

    private fun MediaItem.inBucket(bucketId: String?): Boolean =
        bucketId == null || this.bucketId == bucketId

    private fun sourceComparator(sort: SortOrder): Comparator<MediaItem> = when (sort) {
        SortOrder.NEWEST -> compareByDescending<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.id }
        SortOrder.OLDEST -> compareBy<MediaItem> { it.timelineAtEpochSec }
            .thenBy { it.id }
        SortOrder.NAME -> compareBy<MediaItem> { it.name.lowercase() }
            .thenByDescending { it.timelineAtEpochSec }
            .thenBy { it.id }
    }
}
