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

/** Merges independent per-type keysets; every page fetches at most `limit * number of types` rows. */
@Singleton
@OptIn(FlowPreview::class)
class DefaultMediaRepository @Inject constructor(
    private val source: MediaStoreSource,
) : MediaRepository {
    override val changes: Flow<Unit> = source.changes.debounce(CHANGE_DEBOUNCE_MILLIS)

    override fun countResult(query: LibraryQuery): MediaResult<Int> {
        var total = 0
        for (type in query.filter.types()) {
            when (val result = source.count(type, query.copy(filter = query.filter.forType(type)))) {
                is MediaResult.Found -> total += result.value
                else -> return result
            }
        }
        return MediaResult.Found(total)
    }

    override fun pageAfter(query: LibraryQuery, after: MediaItem?, limit: Int): MediaResult<List<MediaItem>> {
        if (limit <= 0) return MediaResult.Found(emptyList())
        val candidates = mutableListOf<MediaItem>()
        for (type in query.filter.types()) {
            when (val result = source.pageAfter(type, query.copy(filter = query.filter.forType(type)), after, limit)) {
                is MediaResult.Found -> candidates += result.value
                else -> return result
            }
        }
        return MediaResult.Found(
            candidates.distinctBy(MediaItem::uri)
                .sortedWith(MediaOrder.comparator(query.sort))
                .take(limit),
        )
    }

    override fun searchResult(text: String, filter: MediaFilter, limit: Int): MediaResult<List<MediaItem>> {
        val needle = text.trim()
        if (needle.isBlank() || limit <= 0) return MediaResult.Found(emptyList())
        val matches = mutableListOf<MediaItem>()
        for (type in filter.types()) {
            when (val result = source.search(type, needle, limit)) {
                is MediaResult.Found -> matches += result.value
                else -> return result
            }
        }
        return MediaResult.Found(matches.sortedWith(MediaOrder.comparator(SortOrder.NEWEST)).take(limit))
    }

    override fun bucketsResult(filter: MediaFilter): MediaResult<List<Bucket>> {
        val all = mutableListOf<Bucket>()
        for (type in filter.types()) {
            when (val result = source.buckets(type)) {
                is MediaResult.Found -> all += result.value
                else -> return result
            }
        }
        return MediaResult.Found(
            all.groupBy(Bucket::id).map { (_, duplicates) ->
                duplicates.reduce { older, newer ->
                    val preferred = if (newer.latestAtEpochSec > older.latestAtEpochSec) newer else older
                    Bucket(
                        id = older.id,
                        name = preferred.name.ifBlank { older.name },
                        count = older.count + newer.count,
                        coverUri = preferred.coverUri ?: older.coverUri ?: newer.coverUri,
                        latestAtEpochSec = maxOf(older.latestAtEpochSec, newer.latestAtEpochSec),
                    )
                }
            }.sortedWith(
                compareByDescending<Bucket> { it.latestAtEpochSec }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id },
            ),
        )
    }

    override fun itemResult(uri: String): MediaResult<MediaItem> = source.item(uri)
    override fun itemsResult(uris: Collection<String>): MediaResult<MediaItems> = source.items(uris)
}

private fun MediaFilter.types(): List<MediaType> = when (this) {
    MediaFilter.ALL -> MediaType.entries
    MediaFilter.IMAGES -> listOf(MediaType.IMAGE)
    MediaFilter.VIDEOS -> listOf(MediaType.VIDEO)
}

private fun MediaFilter.forType(type: MediaType): MediaFilter = when (type) {
    MediaType.IMAGE -> MediaFilter.IMAGES
    MediaType.VIDEO -> MediaFilter.VIDEOS
}

private const val CHANGE_DEBOUNCE_MILLIS = 200L
