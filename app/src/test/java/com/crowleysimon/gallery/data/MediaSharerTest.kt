package com.crowleysimon.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaSharerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val single = "content://media/external/images/media/1"
    private val second = "content://media/external/images/media/2"

    @Test
    fun oneUriIsASendWithStreamClipDataAndReadGrant() {
        val intent = MediaSharer.intentFor(context, listOf(single), mimeType = "image/jpeg")

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        @Suppress("DEPRECATION")
        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(Uri.parse(single), stream)

        assertNotNull(intent.clipData)
        val clip = intent.clipData!!
        assertEquals(1, clip.itemCount)
        assertEquals(Uri.parse(single), clip.getItemAt(0).uri)
    }

    @Test
    fun manyUrisAreASendMultipleWithEveryStreamAndClipItem() {
        val uris = listOf(single, second)

        val intent = MediaSharer.intentFor(context, uris, mimeType = "image/*")

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("image/*", intent.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        @Suppress("DEPRECATION")
        val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(uris.map(Uri::parse), streams)

        val clip = intent.clipData!!
        assertEquals(2, clip.itemCount)
        assertEquals(uris.map(Uri::parse), (0 until clip.itemCount).map { clip.getItemAt(it).uri })
    }

    @Test
    fun theMimeTypeIsResolvedFromTheFirstSupportedUri() {
        ShadowContentResolver.registerProviderInternal("mime.test", MimeProvider())

        assertEquals(
            "image/jpeg",
            MediaSharer.mimeType(context, listOf("content://mime.test/photo.jpg")),
        )
    }

    @Test
    fun mimeTypeIsSharedOnlyWhenEveryUriAgrees() {
        ShadowContentResolver.registerProviderInternal("mime.test", MimeProvider())

        assertEquals(
            "image/jpeg",
            MediaSharer.mimeType(
                context,
                listOf("content://mime.test/photo.jpg", "content://mime.test/other.jpg"),
            ),
        )
        assertEquals(
            "*/*",
            MediaSharer.mimeType(
                context,
                listOf("content://mime.test/photo.jpg", "content://mime.test/clip.mp4"),
            ),
        )
    }

    @Test
    fun unknownUrisFallBackToAnyMimeType() {
        assertEquals("*/*", MediaSharer.mimeType(context, listOf("content://nobody/photo.jpg")))
        assertEquals("*/*", MediaSharer.mimeType(context, emptyList()))
    }

    @Test
    fun sharingAnEmptySelectionDoesNothing() {
        // Must not throw or open a chooser with no stream.
        MediaSharer.share(context, emptyList())
    }

    private class MimeProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun getType(uri: Uri): String = when (uri.lastPathSegment) {
            "photo.jpg", "other.jpg" -> "image/jpeg"
            "clip.mp4" -> "video/mp4"
            else -> "application/octet-stream"
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0
    }
}
