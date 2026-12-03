package com.crowleysimon.gallery.domain

enum class SortOrder {
    NEWEST,
    OLDEST,
    NAME;

    fun next(): SortOrder = entries[(ordinal + 1) % entries.size]

    fun previous(): SortOrder = entries[(ordinal - 1 + entries.size) % entries.size]
}

enum class MediaFilter {
    ALL,
    IMAGES,
    VIDEOS;

    fun next(): MediaFilter = entries[(ordinal + 1) % entries.size]

    fun previous(): MediaFilter = entries[(ordinal - 1 + entries.size) % entries.size]
}

data class LibraryQuery(
    val sort: SortOrder = SortOrder.NEWEST,
    val filter: MediaFilter = MediaFilter.ALL,
    val bucketId: String? = null,
)
