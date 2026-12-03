package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.FavoriteDao
import com.crowleysimon.gallery.data.FavoriteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * In-memory [FavoriteDao] for viewer tests. [observeAll] applies the same
 * `addedAt`-descending order as the Room query, so a sequence built from the
 * flow is already in Favorites-tab order.
 */
class FakeFavoriteDao(initial: List<FavoriteEntity> = emptyList()) : FavoriteDao {
    private val entries = MutableStateFlow(initial)

    override fun observeAll(): Flow<List<FavoriteEntity>> =
        entries.map { list -> list.sortedByDescending { it.addedAtEpochSec } }

    override suspend fun upsert(entity: FavoriteEntity) {
        entries.value = entries.value.filterNot { it.uri == entity.uri } + entity
    }

    override suspend fun delete(uri: String) {
        entries.value = entries.value.filterNot { it.uri == uri }
    }

    override suspend fun prune(validUris: List<String>) {
        entries.value = entries.value.filter { it.uri in validUris }
    }

    override suspend fun remove(uris: List<String>) {
        val removed = uris.toSet()
        entries.value = entries.value.filterNot { it.uri in removed }
    }

    override suspend fun count(): Int = entries.value.size

    override suspend fun contains(uri: String): Boolean = entries.value.any { it.uri == uri }

    /** Test view of the stored rows, in the same order [observeAll] emits. */
    fun current(): List<FavoriteEntity> = entries.value.sortedByDescending { it.addedAtEpochSec }
}
