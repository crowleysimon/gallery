package com.crowleysimon.gallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * What the app can currently read from MediaStore.
 *
 * [NotRequested] and [Denied] both mean no media is visible, but only the
 * latter may send the user to app settings: offering settings before the
 * system dialog has ever been shown would be a dead end.
 */
sealed interface AccessState {
    data object NotRequested : AccessState
    data object Denied : AccessState
    data object Partial : AccessState
    data object Full : AccessState
}

object AccessChecker {
    /** The three grants requested in one Android 14 dialog. */
    val permissions: Array<String> = arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )

    /**
     * Never assume a grant: read the live permission state on every call.
     * Android 14 reports partial access as `READ_MEDIA_VISUAL_USER_SELECTED`
     * with both media-type grants absent. A single media type granted is also
     * partial, never full.
     */
    fun state(context: Context, permissionAsked: Boolean): AccessState {
        val images = context.isGranted(Manifest.permission.READ_MEDIA_IMAGES)
        val video = context.isGranted(Manifest.permission.READ_MEDIA_VIDEO)
        val selected = context.isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        return when {
            images && video -> AccessState.Full
            selected -> AccessState.Partial
            images || video -> AccessState.Partial
            permissionAsked -> AccessState.Denied
            else -> AccessState.NotRequested
        }
    }

    private fun Context.isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
