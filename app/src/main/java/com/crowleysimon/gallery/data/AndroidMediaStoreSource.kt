package com.crowleysimon.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.net.toUri
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Synchronous MediaStore boundary; callers provide an IO dispatcher. */
@Singleton
class AndroidMediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaStoreSource {
    private val resolver: ContentResolver
        get() = context.contentResolver

    private val visibleSelection: String
        get() = "${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
            "${MediaStore.MediaColumns.IS_TRASHED} = 0"

    override fun count(type: MediaType, query: LibraryQuery): MediaResult<Int> = try {
        val (selection, args) = selectionFor(query)
        resolver.query(type.collectionUri, arrayOf(MediaStore.MediaColumns._ID), args {
            selection(selection, args)
        }, null)?.use { MediaResult.Found(it.count) } ?: MediaResult.Unavailable()
    } catch (error: Exception) {
        MediaResult.Unavailable(error)
    }

    override fun pageAfter(
        type: MediaType,
        query: LibraryQuery,
        after: MediaItem?,
        limit: Int,
    ): MediaResult<List<MediaItem>> {
        if (limit <= 0) return MediaResult.Found(emptyList())
        val (selection, args) = selectionFor(query)
        val keyset = after?.let { MediaStoreOrder.after(query.sort, it, type) }
        return readItems(type, args {
            selection(
                keyset?.let { "($selection) AND (${it.first})" } ?: selection,
                if (keyset == null) args else (args.orEmpty().toList() + keyset.second.toList()).toTypedArray(),
            )
            sort(query.sort)
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        })
    }

    override fun search(type: MediaType, text: String, limit: Int): MediaResult<List<MediaItem>> {
        if (limit <= 0 || text.isBlank()) return MediaResult.Found(emptyList())
        return readItems(type, args {
            selection(
                "$visibleSelection AND LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) LIKE LOWER(?)",
                arrayOf("%$text%"),
            )
            sort(SortOrder.NEWEST)
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        })
    }

    override fun buckets(type: MediaType): MediaResult<List<Bucket>> {
        val projection = arrayOf(
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            "COUNT(*) AS $COLUMN_COUNT",
            "MAX(${MediaStore.MediaColumns._ID}) AS $COLUMN_COVER_ID",
            "MAX(${MediaStoreOrder.TIMELINE_MILLIS}) AS $COLUMN_LATEST",
        )
        return try {
            resolver.query(type.collectionUri, projection, args {
                selection(visibleSelection, null)
                putString(
                    ContentResolver.QUERY_ARG_SQL_GROUP_BY,
                    "${MediaStore.MediaColumns.BUCKET_ID}, ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}",
                )
            }, null)?.use { cursor ->
                MediaResult.Found(buildList {
                    while (cursor.moveToNext()) cursor.toBucket(type)?.let(::add)
                })
            } ?: MediaResult.Unavailable()
        } catch (error: Exception) {
            MediaResult.Unavailable(error)
        }
    }

    override fun item(uri: String): MediaResult<MediaItem> {
        val parsed = uri.toUri()
        val type = typeOf(parsed)
        // Explicitly opened documents/files remain readable outside the library.
        if (parsed.scheme == "file" || parsed.authority != MediaStore.AUTHORITY) {
            // The viewer owns explicit-open metadata. Do not mistake an
            // arbitrary document path for an image merely because its type
            // cannot be read at this boundary.
            return type?.let { MediaResult.Found(externalItem(parsed, it)) } ?: MediaResult.ConfirmedMissing
        }
        if (type == null) return MediaResult.ConfirmedMissing
        return try {
            resolver.query(parsed, ITEM_PROJECTION, args { selection(visibleSelection, null) }, null)
                ?.use { cursor ->
                    while (cursor.moveToNext()) {
                        cursor.toMediaItem(type)?.let { return MediaResult.Found(it) }
                    }
                    MediaResult.ConfirmedMissing
                } ?: MediaResult.Unavailable()
        } catch (error: Exception) {
            MediaResult.Unavailable(error)
        }
    }

    override fun items(uris: Collection<String>): MediaResult<MediaItems> {
        if (uris.isEmpty()) return MediaResult.Found(MediaItems(emptyList()))
        val resolved = mutableMapOf<String, MediaItem>()
        val missing = mutableSetOf<String>()
        val library = uris.mapNotNull { raw -> LibraryId.parse(raw)?.let { raw to it } }
        val direct = uris.filter { LibraryId.parse(it) == null }
        for (chunk in library.chunked(BATCH_SIZE)) {
            for (type in MediaType.entries) {
                val typed = chunk.filter { it.second.type == type }
                if (typed.isEmpty()) continue
                when (val result = itemsByIds(type, typed.map { it.second.id })) {
                    is MediaResult.Found -> result.value.forEach { item -> resolved[item.uri] = item }
                    MediaResult.ConfirmedMissing -> return MediaResult.ConfirmedMissing
                    is MediaResult.Unavailable -> return MediaResult.Unavailable(result.cause)
                }
            }
        }
        library.forEach { (raw, _) -> if (raw !in resolved) missing += raw }
        for (raw in direct) {
            when (val result = item(raw)) {
                is MediaResult.Found -> resolved[raw] = result.value
                    MediaResult.ConfirmedMissing -> missing += raw
                is MediaResult.Unavailable -> return MediaResult.Unavailable(result.cause)
            }
        }
        return MediaResult.Found(MediaItems(uris.mapNotNull(resolved::get), missing))
    }

    private fun itemsByIds(type: MediaType, ids: List<Long>): MediaResult<List<MediaItem>> {
        val placeholders = ids.joinToString(",") { "?" }
        return readItems(type, args {
            selection(
                "$visibleSelection AND ${MediaStore.MediaColumns._ID} IN ($placeholders)",
                ids.map(Long::toString).toTypedArray(),
            )
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, MediaStore.MediaColumns._ID + " ASC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, ids.size)
        })
    }

    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private fun readItems(type: MediaType, args: Bundle): MediaResult<List<MediaItem>> = try {
        resolver.query(type.collectionUri, ITEM_PROJECTION, args, null)?.use { cursor ->
            MediaResult.Found(buildList {
                while (cursor.moveToNext()) cursor.toMediaItem(type)?.let(::add)
            })
        } ?: MediaResult.Unavailable()
    } catch (error: Exception) {
        MediaResult.Unavailable(error)
    }

    private fun selectionFor(query: LibraryQuery): Pair<String, Array<String>?> {
        val bucketId = query.bucketId
        return if (bucketId == null) visibleSelection to null
        else "$visibleSelection AND ${MediaStore.MediaColumns.BUCKET_ID} = ?" to arrayOf(bucketId)
    }

    private fun args(block: Bundle.() -> Unit): Bundle = Bundle().apply(block)

    private fun Bundle.selection(sql: String, args: Array<String>?) {
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sql)
        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
    }

    private fun Bundle.sort(sort: SortOrder) {
        putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, MediaStoreOrder.sql(sort))
    }

    private fun typeOf(uri: Uri): MediaType? = when {
        uri.pathSegments.contains("images") -> MediaType.IMAGE
        uri.pathSegments.contains("video") -> MediaType.VIDEO
        else -> null
    }

    private fun externalItem(uri: Uri, type: MediaType) = MediaItem(
        id = 0L, uri = uri.toString(), type = type,
        name = uri.lastPathSegment.orEmpty(), sizeBytes = 0L, width = 0, height = 0,
        durationMs = 0L, takenAtEpochSec = 0L, addedAtEpochSec = 0L,
        bucketId = "", bucketName = "", mimeType = "",
    )

    private fun Cursor.toMediaItem(type: MediaType): MediaItem? {
        val id = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
        if (id <= 0L) return null
        val dateTakenMillis = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN))
        return MediaItem(
            id = id, uri = mediaContentUri(type, id).toString(), type = type,
            name = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)).orEmpty(),
            sizeBytes = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)),
            width = getInt(getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)),
            height = getInt(getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)),
            durationMs = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)),
            takenAtEpochSec = if (dateTakenMillis > 0L) dateTakenMillis / 1_000L else 0L,
            addedAtEpochSec = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)),
            bucketId = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)).orEmpty(),
            bucketName = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)).orEmpty(),
            mimeType = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)).orEmpty(),
        )
    }

    private fun Cursor.toBucket(type: MediaType): Bucket? {
        val id = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)) ?: return null
        val coverId = getLong(getColumnIndexOrThrow(COLUMN_COVER_ID))
        if (coverId <= 0L) return null
        return Bucket(
            id = id,
            name = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)).orEmpty(),
            count = getInt(getColumnIndexOrThrow(COLUMN_COUNT)),
            coverUri = mediaContentUri(type, coverId).toString(),
            latestAtEpochSec = getLong(getColumnIndexOrThrow(COLUMN_LATEST)) / 1_000L,
        )
    }

    private data class LibraryId(val raw: String, val id: Long, val type: MediaType) {
        companion object {
            fun parse(raw: String): LibraryId? {
                val uri = raw.toUri()
                val type = when {
                    uri.authority != MediaStore.AUTHORITY -> return null
                    uri.pathSegments.contains("images") -> MediaType.IMAGE
                    uri.pathSegments.contains("video") -> MediaType.VIDEO
                    else -> return null
                }
                val id = uri.lastPathSegment?.toLongOrNull()?.takeIf { it > 0 } ?: return null
                return LibraryId(raw, id, type)
            }
        }
    }

    private companion object {
        const val BATCH_SIZE = 256
        const val COLUMN_COUNT = "gallery_count"
        const val COLUMN_COVER_ID = "gallery_cover_id"
        const val COLUMN_LATEST = "gallery_latest"
        val ITEM_PROJECTION = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
        )
    }
}
