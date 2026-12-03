package com.crowleysimon.gallery.domain

object Selection {
    fun toggle(selected: Set<String>, uri: String): Set<String> =
        if (uri in selected) selected - uri else selected + uri

    fun all(items: List<MediaItem>): Set<String> = items.map { it.uri }.toSet()

    fun none(): Set<String> = emptySet()
}
