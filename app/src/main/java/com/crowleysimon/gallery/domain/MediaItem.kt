package com.crowleysimon.gallery.domain

data class MediaItem(
    val id: Long,
    val uri: String,
    val type: MediaType,
    val name: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val takenAtEpochSec: Long,
    val addedAtEpochSec: Long,
    val bucketId: String,
    val bucketName: String,
    val mimeType: String,
) {
    val timelineAtEpochSec: Long
        get() = if (takenAtEpochSec > 0) takenAtEpochSec else addedAtEpochSec
}
