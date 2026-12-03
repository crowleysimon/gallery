package com.crowleysimon.gallery.domain

data class GalleryGroup(
    val title: DateGroupLabel?,
    val items: List<MediaItem>,
)
