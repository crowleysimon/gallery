package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.MediaItems
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.data.MediaStoreSource
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaOrder
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** In-memory provider with typed exceptions, keyset reads and query counters. */
class FakeMediaStoreSource(seed: List<MediaItem> = emptyList()) : MediaStoreSource {
    private val items = CopyOnWriteArrayList(seed)
    private val changeBus = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    override val changes: Flow<Unit> = changeBus
    var unavailable: Boolean = false
    var unavailableUris: Set<String> = emptySet()
    val rowsRead = AtomicInteger()

    fun emitChange() { changeBus.tryEmit(Unit) }
    fun emitChanges(count: Int) { repeat(count) { emitChange() } }
    fun add(item: MediaItem) { items += item; emitChange() }
    fun addAll(newItems: List<MediaItem>) { items += newItems; emitChange() }
    fun remove(uri: String) { items.removeAll { it.uri == uri }; emitChange() }
    @Synchronized fun seed(newItems: List<MediaItem>) { items.clear(); items += newItems }
    fun all(): List<MediaItem> = items.toList()

    private fun fail(): MediaResult.Unavailable? =
        if (unavailable) MediaResult.Unavailable(IllegalStateException("provider unavailable")) else null

    override fun count(type: MediaType, query: LibraryQuery): MediaResult<Int> {
        fail()?.let { return it }
        return MediaResult.Found(items.count { it.type == type && it.inBucket(query.bucketId) })
    }

    override fun pageAfter(type: MediaType, query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>> {
        fail()?.let { return it }
        if (limit <= 0) return MediaResult.Found(emptyList())
        val comparator = sourceComparator(query.sort)
        val result = items.filter { it.type == type && it.inBucket(query.bucketId) }
            .sortedWith(comparator).filter { after == null || comparator.compare(it, after) > 0 }.take(limit)
        rowsRead.addAndGet(result.size)
        return MediaResult.Found(result)
    }

    override fun search(type: MediaType, text: String, limit: Int): MediaResult<List<MediaItem>> {
        fail()?.let { return it }
        return MediaResult.Found(if (limit <= 0) emptyList() else items
            .filter { it.type == type && it.name.contains(text, ignoreCase = true) }
            .sortedWith(sourceComparator(SortOrder.NEWEST)).take(limit))
    }

    override fun buckets(type: MediaType): MediaResult<List<Bucket>> {
        fail()?.let { return it }
        return MediaResult.Found(items.filter { it.type == type }.groupBy { it.bucketId to it.bucketName }
            .map { (key, group) ->
                val cover = group.maxByOrNull { it.id }
                Bucket(key.first, key.second, group.size, cover?.uri, group.maxOfOrNull { it.timelineAtEpochSec } ?: 0)
            })
    }

    override fun item(uri: String): MediaResult<MediaItem> {
        fail()?.let { return it }
        if (uri in unavailableUris) return MediaResult.Unavailable(IllegalStateException(uri))
        return items.firstOrNull { it.uri == uri }?.let { MediaResult.Found(it) } ?: MediaResult.ConfirmedMissing
    }

    override fun items(uris: Collection<String>): MediaResult<MediaItems> {
        fail()?.let { return it }
        if (uris.any { it in unavailableUris }) return MediaResult.Unavailable(IllegalStateException("batch failed"))
        val found = uris.mapNotNull { raw -> items.firstOrNull { it.uri == raw } }
        val foundUris = found.mapTo(mutableSetOf()) { it.uri }
        return MediaResult.Found(MediaItems(found, uris.filterNot { it in foundUris }.toSet()))
    }

    private fun MediaItem.inBucket(bucketId: String?) = bucketId == null || this.bucketId == bucketId

    // Even a same-type result window needs the global type tiebreak when its
    // `after` cursor came from the other, independently numbered collection.
    private fun sourceComparator(sort: SortOrder): Comparator<MediaItem> =
        MediaOrder.comparator(sort)
}
