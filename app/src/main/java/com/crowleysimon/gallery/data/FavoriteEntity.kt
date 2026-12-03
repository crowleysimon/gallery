package com.crowleysimon.gallery.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_media")
data class FavoriteEntity(
    @PrimaryKey val uri: String,
    val addedAtEpochSec: Long,
)
