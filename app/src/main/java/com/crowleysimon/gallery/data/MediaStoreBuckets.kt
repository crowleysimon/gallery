package com.crowleysimon.gallery.data

import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.MediaType

/** Projection aliases used by the grouped bucket query. */
internal const val COLUMN_COUNT = "count"
internal const val COLUMN_COVER_ID = "cover_id"
internal const val COLUMN_LATEST = "latest"

internal val MediaType.collectionUri: Uri
    get() = when (this) {
        MediaType.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        MediaType.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    }

internal fun mediaContentUri(type: MediaType, id: Long): Uri =
    ContentUris.withAppendedId(type.collectionUri, id)

/**
 * Maps one row of the grouped bucket projection:
 * `BUCKET_ID, BUCKET_DISPLAY_NAME, COUNT(*) AS count, MAX(_ID) AS cover_id,
 * MAX(CASE WHEN date_taken >= 1000 THEN date_taken ELSE date_added * 1000 END)
 * AS latest`. `latest` is milliseconds; [Bucket] stores seconds. The millisecond
 * expression is the same timeline as [MediaStoreOrder], including the added-at
 * fallback for rows without a capture date.
 */
internal fun Cursor.toBucket(type: MediaType): Bucket? {
    val bucketId = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID))
        ?: return null
    val name = getString(getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME))
        .orEmpty()
    val count = getInt(getColumnIndexOrThrow(COLUMN_COUNT))
    val coverId = getLongOrNull(getColumnIndexOrThrow(COLUMN_COVER_ID))
    val latestMillis = getLongOrNull(getColumnIndexOrThrow(COLUMN_LATEST)) ?: 0L
    return Bucket(
        id = bucketId,
        name = name,
        count = count,
        coverUri = coverId?.let { mediaContentUri(type, it).toString() },
        latestAtEpochSec = (latestMillis / 1_000L).coerceAtLeast(0L),
    )
}

private fun Cursor.getLongOrNull(index: Int): Long? =
    if (isNull(index)) null else getLong(index)
