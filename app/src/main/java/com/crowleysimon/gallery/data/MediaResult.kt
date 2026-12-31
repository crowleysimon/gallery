package com.crowleysimon.gallery.data

/** One successful provider result or an explicit reason it must not be treated as empty. */
sealed interface MediaResult<out T> {
    data class Found<T>(val value: T) : MediaResult<T>
    data object ConfirmedMissing : MediaResult<Nothing>
    data class Unavailable(val cause: Throwable? = null) : MediaResult<Nothing>
}

data class MediaItems(
    val items: List<com.crowleysimon.gallery.domain.MediaItem> = emptyList(),
    val confirmedMissing: Set<String> = emptySet(),
)
