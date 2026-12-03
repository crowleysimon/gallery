package com.crowleysimon.gallery.data

import android.Manifest
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.GalleryApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessCheckerTest {
    private val application = ApplicationProvider.getApplicationContext<GalleryApplication>()

    @Test
    fun noRequestAndNoGrantsIsNotRequested() {
        assertEquals(
            AccessState.NotRequested,
            AccessChecker.state(application, permissionAsked = false),
        )
    }

    @Test
    fun askedWithNoGrantsIsDenied() {
        assertEquals(
            AccessState.Denied,
            AccessChecker.state(application, permissionAsked = true),
        )
    }

    @Test
    fun visualSelectionOnlyIsPartial() {
        shadowOf(application).grantPermissions(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

        assertEquals(
            AccessState.Partial,
            AccessChecker.state(application, permissionAsked = true),
        )
    }

    @Test
    fun bothMediaTypesAreFullEvenAlongsideVisualSelection() {
        shadowOf(application).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )

        assertEquals(
            AccessState.Full,
            AccessChecker.state(application, permissionAsked = true),
        )
    }

    @Test
    fun aSingleMediaTypeIsPartialNeverFull() {
        shadowOf(application).grantPermissions(Manifest.permission.READ_MEDIA_IMAGES)

        assertEquals(
            AccessState.Partial,
            AccessChecker.state(application, permissionAsked = true),
        )
    }

    @Test
    fun requestedPermissionsCoverTheThreeMediaGrants() {
        assertEquals(
            setOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            ),
            AccessChecker.permissions.toSet(),
        )
    }
}
