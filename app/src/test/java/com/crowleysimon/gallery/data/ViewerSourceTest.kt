package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.nav.screenForKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerSourceTest {
    private val uri = "content://media/external/images/media/1"

    @Test
    fun allFourFormsRoundTripThroughTheViewerSaveKeyWithBothVideoFlags() {
        val sources = listOf(
            ViewerSource.photos(),
            ViewerSource.album("bucket/one two: with punctuation"),
            ViewerSource.favorites(),
            ViewerSource.search("beach \"sun\" — 2026"),
        )

        sources.forEach { source ->
            listOf(false, true).forEach { autoplay ->
                val screen = Screen.Viewer(uri, source, autoplayVideo = autoplay)
                assertEquals(screen, screenForKey(screen.saveKey()))
            }
        }
    }

    @Test
    fun thePlayFlagOnlyAppearsInTheSaveKeyWhenSet() {
        val source = ViewerSource.photos()
        val paused = Screen.Viewer(uri, source)
        val playing = Screen.Viewer(uri, source, autoplayVideo = true)

        assertEquals(2, paused.saveKey().removePrefix("viewer:").split(':').size)
        assertEquals(3, playing.saveKey().removePrefix("viewer:").split(':').size)
        assertEquals(playing, screenForKey(playing.saveKey()))
        assertNull(screenForKey("viewer:${paused.saveKey().removePrefix("viewer:")}:bogus"))
    }

    @Test
    fun photosAndAlbumsMapToLibraryQueries() {
        assertEquals(LibraryQuery(), ViewerSource.photos().query())
        assertEquals(
            LibraryQuery(bucketId = "bucket/one two"),
            ViewerSource.album("bucket/one two").query(),
        )
        assertNull(ViewerSource.favorites().query())
        assertNull(ViewerSource.search("beach").query())
    }

    @Test
    fun searchTextIsDecodedOnlyForSearchSources() {
        assertEquals("beach \"sun\" — 2026", ViewerSource.search("beach \"sun\" — 2026").searchText())
        assertNull(ViewerSource.photos().searchText())
        assertNull(ViewerSource.album("camera").searchText())
        assertNull(ViewerSource.favorites().searchText())
    }

    @Test
    fun parseAcceptsEveryKnownForm() {
        val sources = listOf(
            ViewerSource.photos(),
            ViewerSource.album("bucket/one two"),
            ViewerSource.favorites(),
            ViewerSource.search("beach \"sun\" — 2026"),
        )

        sources.forEach { source ->
            assertEquals(source, ViewerSource.parse(source.raw))
        }
    }

    @Test
    fun malformedOrUnknownSourcesFallBackToPhotos() {
        listOf(
            "",
            "wat",
            "album:",
            "album:!!!",
            "search:",
            "search:%%%",
            "photos:extra",
        ).forEach { raw ->
            assertEquals("raw=$raw", ViewerSource.photos(), ViewerSource.parse(raw))
        }
    }
}
