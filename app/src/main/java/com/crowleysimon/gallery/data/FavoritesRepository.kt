package com.crowleysimon.gallery.data

import java.time.Clock
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FavoritesRepository @Inject constructor(
    private val dao: FavoriteDao,
    private val clock: Clock,
) {
    val favorites: Flow<List<FavoriteEntity>> = dao.observeAll()

    suspend fun toggle(uri: String) {
        if (dao.contains(uri)) {
            dao.delete(uri)
        } else {
            dao.upsert(FavoriteEntity(uri, clock.instant().epochSecond))
        }
    }

    suspend fun isFavorite(uri: String): Boolean = dao.contains(uri)

    /**
     * Callers must only invoke this while full media access is granted. Under
     * partial access, a missing URI may simply be unselected, not deleted.
     */
    suspend fun prune(validUris: List<String>) {
        dao.prune(validUris)
    }

    /**
     * Removes only the named favorite rows. Lazy prune uses this instead of
     * [prune] so a row added after a caller's snapshot can never be swept away.
     */
    suspend fun remove(uris: List<String>) {
        if (uris.isNotEmpty()) dao.remove(uris)
    }
}
