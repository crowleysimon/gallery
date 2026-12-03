package com.crowleysimon.gallery.domain

data class Bucket(
    val id: String,
    val name: String,
    val count: Int,
    val coverUri: String?,
    val latestAtEpochSec: Long,
)
