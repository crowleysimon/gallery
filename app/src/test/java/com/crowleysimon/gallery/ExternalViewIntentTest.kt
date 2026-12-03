package com.crowleysimon.gallery

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.saveable.SaverScope
import com.crowleysimon.gallery.data.ExternalViewerMeta
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.NavigatorSaver
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.nav.screenForKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExternalViewIntentTest {

    @Test
    fun parsesValidImageContentUri() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/holiday.jpg")
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")

        val screen = parseExternalViewIntent(intent)

        assertNotNull(screen)
        assertEquals(uri.toString(), screen!!.uri)
        assertFalse(screen.autoplayVideo)
        assertFalse(screen.startSlideshow)
        assertTrue(screen.source.isExternal)
        assertEquals(
            ExternalViewerMeta(
                type = MediaType.IMAGE,
                mimeType = "image/jpeg",
                displayName = "holiday.jpg",
            ),
            screen.source.externalMeta(),
        )
    }

    @Test
    fun parsesValidVideoContentUriAndEnablesAutoplay() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/clip.mp4")
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")

        val screen = parseExternalViewIntent(intent)

        assertNotNull(screen)
        assertEquals(uri.toString(), screen!!.uri)
        assertTrue(screen.autoplayVideo)
        assertFalse(screen.startSlideshow)
        assertTrue(screen.source.isExternal)
        assertEquals(
            ExternalViewerMeta(
                type = MediaType.VIDEO,
                mimeType = "video/mp4",
                displayName = "clip.mp4",
            ),
            screen.source.externalMeta(),
        )
    }

    @Test
    fun fallsBackToResolverMimeTypeAndDisplayNameWhenIntentTypeIsMissing() {
        val uri = Uri.parse("content://com.example.provider/item/42")
        val intent = Intent(Intent.ACTION_VIEW, uri)

        val screen = parseExternalViewIntent(
            intent = intent,
            resolveMimeType = { "image/png" },
            resolveDisplayName = { "receipt.png" },
        )

        assertNotNull(screen)
        assertEquals(
            ExternalViewerMeta(
                type = MediaType.IMAGE,
                mimeType = "image/png",
                displayName = "receipt.png",
            ),
            screen!!.source.externalMeta(),
        )
    }

    @Test
    fun infersMimeTypeFromFileUriExtensionWhenTypeIsOmitted() {
        val uri = Uri.parse("file:///storage/emulated/0/Download/movie.mkv")
        val intent = Intent(Intent.ACTION_VIEW, uri)

        val screen = parseExternalViewIntent(intent)

        assertNotNull(screen)
        assertTrue(screen!!.autoplayVideo)
        assertEquals(MediaType.VIDEO, screen.source.externalMeta()?.type)
        assertEquals("movie.mkv", screen.source.externalMeta()?.displayName)
    }

    @Test
    fun returnsNullForNullOrInvalidUrisAndUnsupportedMimeTypes() {
        assertNull(parseExternalViewIntent(null))
        assertNull(parseExternalViewIntent(Intent(Intent.ACTION_VIEW)))
        assertNull(
            parseExternalViewIntent(
                Intent(Intent.ACTION_VIEW).setDataAndType(
                    Uri.parse("https://example.com/photo.jpg"),
                    "image/jpeg",
                ),
            ),
        )
        assertNull(
            parseExternalViewIntent(
                Intent(Intent.ACTION_VIEW).setDataAndType(
                    Uri.parse("content://com.crowleysimon.files.fileprovider/files/doc.pdf"),
                    "application/pdf",
                ),
            ),
        )
        assertNull(
            parseExternalViewIntent(
                Intent(Intent.ACTION_VIEW, Uri.parse("content://com.example.provider/unknown")),
            ),
        )
    }

    @Test
    fun returnsNullForNonViewIntents() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/holiday.jpg")
        assertNull(parseExternalViewIntent(Intent(Intent.ACTION_MAIN)))
        assertNull(
            parseExternalViewIntent(
                Intent(Intent.ACTION_SEND).setDataAndType(uri, "image/jpeg"),
            ),
        )
    }

    @Test
    fun externalViewerSourceAndNavigatorStackRoundTrip() {
        val source = ViewerSource.external(
            type = MediaType.VIDEO,
            mimeType = "video/mp4",
            displayName = "summer clip.mp4",
        )
        assertEquals(source, ViewerSource.parse(source.raw))

        val screen = Screen.Viewer(
            uri = "content://com.crowleysimon.files.fileprovider/files/summer%20clip.mp4",
            source = source,
            autoplayVideo = true,
        )
        assertEquals(screen, screenForKey(screen.saveKey()))

        val navigator = Navigator(listOf(screen))
        val saved = with(NavigatorSaver) {
            SaverScope { true }.save(navigator)
        }
        @Suppress("UNCHECKED_CAST")
        val restored = NavigatorSaver.restore(saved as List<String>)
        assertEquals(listOf(screen.saveKey()), restored?.saveKeys())
        assertEquals(screen, restored?.current)
    }
}
