package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaOrder
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce

/**
 * Merges the per-type MediaStore windows into one global window.
 *
 * Each type is read with the same ordering contract as
 * [MediaOrder.comparator], so fetching `offset + limit` rows from every type and
 * sorting them client-side yields the global first page without skips or
 * duplicates.
 */
@Singleton
@OptIn(FlowPreview::class)
class DefaultMediaRepository @Inject constructor(
    private val source: MediaStoreSource,
) : MediaRepository {

    override fun count(query: LibraryQuery): Int =
        types(query.filter).sumOf { source.count(it, query) }

    override fun page(query: LibraryQuery, offset: Int, limit: Int): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val safeOffset = offset.coerceAtLeast(0)
        val fetch = (safeOffset.toLong() + limit)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        return types(query.filter)
            .flatMap { source.page(it, query, 0, fetch) }
            .sortedWith(MediaOrder.comparator(query.sort))
            .drop(safeOffset)
            .take(limit)
    }

    override fun item(uri: String): MediaItem? = source.item(uri)

    override fun items(uris: List<String>): List<MediaItem> = uris.mapNotNull(source::item)

    override fun search(text: String, filter: MediaFilter, limit: Int): List<MediaItem> {
        if (limit <= 0 || text.isBlank()) return emptyList()
        return types(filter)
            .flatMap { source.search(it, text, limit) }
            .sortedWith(MediaOrder.comparator(SortOrder.NEWEST))
            .take(limit)
    }

    override fun buckets(filter: MediaFilter): List<Bucket> =
        mergeBuckets(types(filter).flatMap(source::buckets))

    override val changes: Flow<Unit> = source.changes.debounce(CHANGE_DEBOUNCE_MILLIS)

    private fun types(filter: MediaFilter): List<MediaType> = when (filter) {
        MediaFilter.ALL -> listOf(MediaType.IMAGE, MediaType.VIDEO)
        MediaFilter.IMAGES -> listOf(MediaType.IMAGE)
        MediaFilter.VIDEOS -> listOf(MediaType.VIDEO)
    }

    /**
     * Same bucket id across collections becomes one album: counts add, the
     * newer side supplies the name and cover, and the latest timestamp is the
     * maximum. Newest activity first, then name/id for a stable list.
     */
    private fun mergeBuckets(buckets: List<Bucket>): List<Bucket> {
        val merged = LinkedHashMap<String, Bucket>()
        for (bucket in buckets) {
            val previous = merged[bucket.id]
            merged[bucket.id] = if (previous == null) {
                bucket
            } else {
                val newer = if (bucket.latestAtEpochSec > previous.latestAtEpochSec) {
                    bucket
                } else {
                    previous
                }
                Bucket(
                    id = bucket.id,
                    name = newer.name.ifBlank { previous.name },
                    count = previous.count + bucket.count,
                    coverUri = newer.coverUri ?: previous.coverUri ?: bucket.coverUri,
                    latestAtEpochSec = maxOf(previous.latestAtEpochSec, bucket.latestAtEpochSec),
                )
            }
        }
        return merged.values.sortedWith(
            compareByDescending<Bucket> { it.latestAtEpochSec }
                .thenBy { it.name.lowercase() }
                .thenBy { it.id },
        )
    }

    private companion object {
        const val CHANGE_DEBOUNCE_MILLIS = 200L
    }
}
