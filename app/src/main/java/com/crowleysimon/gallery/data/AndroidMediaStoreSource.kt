package com.crowleysimon.gallery.data

import androidx.core.net.toUri

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * MediaStore-backed source. Synchronous by contract: callers own the IO
 * dispatcher. Cursor behaviour here is verified by the device checklist; the
 * repository's merge/window logic is covered by JVM tests against a fake.
 *
 * Ordering: MediaStore sorts with [MediaStoreOrder], the same whole-second
 * timeline the Kotlin comparator uses (taken-at falling back to added-at),
 * with the numeric `_id` as the tiebreak. Sorting by a plain column or by
 * milliseconds would misplace items across page boundaries.
 */
@Singleton
class AndroidMediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaStoreSource {

    private val resolver: ContentResolver
        get() = context.contentResolver

    private val visibleSelection: String
        get() = "${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
            "${MediaStore.MediaColumns.IS_TRASHED} = 0"

    override fun count(type: MediaType, query: LibraryQuery): Int {
        val (selection, selectionArgs) = selectionFor(query)
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            selectionArgs?.let {
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, it)
            }
        }
        return try {
            resolver.query(
                type.collectionUri,
                arrayOf(MediaStore.MediaColumns._ID),
                args,
                null,
            )?.use { it.count } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    override fun page(
        type: MediaType,
        query: LibraryQuery,
        offset: Int,
        limit: Int,
    ): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val (selection, selectionArgs) = selectionFor(query)
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            selectionArgs?.let {
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, it)
            }
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, MediaStoreOrder.sql(query.sort))
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(ContentResolver.QUERY_ARG_OFFSET, offset.coerceAtLeast(0))
        }
        return readItems(type, args)
    }

    override fun search(type: MediaType, text: String, limit: Int): List<MediaItem> {
        if (limit <= 0 || text.isBlank()) return emptyList()
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "$visibleSelection AND LOWER(${MediaStore.MediaColumns.DISPLAY_NAME}) " +
                    "LIKE LOWER(?)",
            )
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$text%"))
            putString(
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                MediaStoreOrder.sql(SortOrder.NEWEST),
            )
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        return readItems(type, args)
    }

    override fun buckets(type: MediaType): List<Bucket> {
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, visibleSelection)
            putString(
                ContentResolver.QUERY_ARG_SQL_GROUP_BY,
                "${MediaStore.MediaColumns.BUCKET_ID}, " +
                    MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            )
        }
        val projection = arrayOf(
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            "COUNT(*) AS $COLUMN_COUNT",
            "MAX(${MediaStore.MediaColumns._ID}) AS $COLUMN_COVER_ID",
            "MAX(${MediaStoreOrder.TIMELINE_MILLIS}) AS $COLUMN_LATEST",
        )
        return try {
            resolver.query(type.collectionUri, projection, args, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        cursor.toBucket(type)?.let(::add)
                    }
                }
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun item(uri: String): MediaItem? {
        val parsed = uri.toUri()
        val type = typeOf(parsed) ?: return null
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, visibleSelection)
        }
        return try {
            resolver.query(parsed, ITEM_PROJECTION, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.toMediaItem(type) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        resolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }

    private fun readItems(type: MediaType, args: Bundle): List<MediaItem> = try {
        resolver.query(type.collectionUri, ITEM_PROJECTION, args, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    cursor.toMediaItem(type)?.let(::add)
                }
            }
        } ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    private fun selectionFor(query: LibraryQuery): Pair<String, Array<String>?> {
        val bucketId = query.bucketId
        return if (bucketId == null) {
            visibleSelection to null
        } else {
            "$visibleSelection AND ${MediaStore.MediaColumns.BUCKET_ID} = ?" to arrayOf(bucketId)
        }
    }

    private fun typeOf(uri: Uri): MediaType? {
        val segments = uri.pathSegments
        return when {
            segments.contains("images") -> MediaType.IMAGE
            segments.contains("video") -> MediaType.VIDEO
            else -> null
        }
    }

    private fun Cursor.toMediaItem(type: MediaType): MediaItem? {
        val id = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
        if (id <= 0L) return null
        val dateTakenMillis = getLong(
            getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN),
        )
        return MediaItem(
            id = id,
            uri = mediaContentUri(type, id).toString(),
            type = type,
            name = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME))
                .orEmpty(),
            sizeBytes = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)),
            width = getInt(getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)),
            height = getInt(getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)),
            durationMs = getLong(getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)),
            takenAtEpochSec = if (dateTakenMillis > 0L) dateTakenMillis / 1_000L else 0L,
            addedAtEpochSec = getLong(
                getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED),
            ),
            bucketId = getString(
                getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID),
            ).orEmpty(),
            bucketName = getString(
                getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME),
            ).orEmpty(),
            mimeType = getString(
                getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE),
            ).orEmpty(),
        )
    }

    private companion object {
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
