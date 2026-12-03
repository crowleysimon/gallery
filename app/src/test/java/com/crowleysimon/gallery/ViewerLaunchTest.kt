package com.crowleysimon.gallery

import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerLaunchTest {
    @Test
    fun callOnAPhotoStartsASlideshowFromTheGivenSource() {
        val item = galleryItem(0)

        val screen = viewerForGridCall(item, ViewerSource.favorites())

        assertEquals(item.uri, screen.uri)
        assertEquals(ViewerSource.favorites(), screen.source)
        assertTrue(screen.startSlideshow)
        assertFalse(screen.autoplayVideo)
    }

    @Test
    fun callOnAVideoAutoplaysAndDoesNotStartASlideshow() {
        val item = galleryItem(0, name = "Clip.mp4", type = MediaType.VIDEO)

        val screen = viewerForGridCall(item, ViewerSource.album("camera"))

        assertEquals(item.uri, screen.uri)
        assertEquals(ViewerSource.album("camera"), screen.source)
        assertTrue(screen.autoplayVideo)
        assertFalse(screen.startSlideshow)
    }

    @Test
    fun callDefaultsToThePhotosSequence() {
        val item = galleryItem(0)

        val screen = viewerForGridCall(item)

        assertEquals(ViewerSource.photos(), screen.source)
        assertTrue(screen.startSlideshow)
    }
}
