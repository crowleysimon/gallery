package com.crowleysimon.gallery.data

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Builds the system delete-consent request. All failures are reported as a
 * null sender so the coordinator can surface an honest message: an item the
 * provider refuses to delete must not crash the app.
 */
interface MediaDeleter {
    fun requestDelete(uris: List<String>): IntentSender?
}

class AndroidMediaDeleter @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaDeleter {
    override fun requestDelete(uris: List<String>): IntentSender? {
        if (uris.isEmpty()) return null
        return try {
            MediaStore.createDeleteRequest(
                context.contentResolver,
                uris.map(Uri::parse),
            ).intentSender
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            // A provider can fail in provider-specific ways (for example a
            // RemoteException wrapped by the resolver); report it as Failed.
            null
        }
    }
}
