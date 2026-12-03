package com.crowleysimon.gallery

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = GalleryApplication::class, sdk = [34])
class SmokeTest {
    @Test
    fun galleryApplicationBoots() {
        val application = ApplicationProvider.getApplicationContext<GalleryApplication>()
        assertTrue(application.packageName.startsWith("com.crowleysimon.gallery"))
    }
}
