package com.crowleysimon.gallery.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite_media ORDER BY addedAtEpochSec DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteEntity)

    @Query("DELETE FROM favorite_media WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM favorite_media WHERE uri NOT IN (:validUris)")
    suspend fun prune(validUris: List<String>)

    /**
     * Targeted removal for lazy prune. Unlike [prune], this can never touch a
     * row that was not named by the caller.
     */
    @Query("DELETE FROM favorite_media WHERE uri IN (:uris)")
    suspend fun remove(uris: List<String>)

    @Query("SELECT COUNT(*) FROM favorite_media")
    suspend fun count(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_media WHERE uri = :uri)")
    suspend fun contains(uri: String): Boolean
}
