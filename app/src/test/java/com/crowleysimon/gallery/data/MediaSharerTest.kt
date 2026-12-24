package com.crowleysimon.gallery.data

import android.content.ActivityNotFoundException
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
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

    @Before
    fun clearShareCache() {
        // FileProvider caches its authority root across Robolectric sandboxes.
        FileProvider::class.java.getDeclaredField("sCache").apply {
            isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val roots = get(null) as HashMap<String, *>
            synchronized(roots) { roots.clear() }
        }
        stagingDirectory().deleteRecursively()
    }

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

    @Test
    fun interruptedFileCopyRemovesPartialAndEarlierBatchStagingOnly() {
        val existing = stagingDirectory().resolve("existing").apply { writeText("keep") }

        var openCount = 0
        assertThrows(java.io.IOException::class.java) {
            MediaSharer.prepare(
                context,
                listOf(
                    "file:${sourceFile("first.jpg").absolutePath}",
                    "file:${sourceFile("second.jpg").absolutePath}",
                ),
                uriForFile = ::stagedContentUri,
                openInput = { uri ->
                    if (++openCount == 1) {
                        context.contentResolver.openInputStream(uri)
                    } else {
                        object : java.io.InputStream() {
                            var remaining = 3
                            override fun read(): Int {
                                if (remaining-- > 0) return 7
                                throw java.io.IOException("provider copy interrupted")
                            }
                        }
                    }
                },
            )
        }

        assertEquals(2, openCount)

        assertEquals(setOf("existing"), stagingDirectory().list()?.toSet())
        assertEquals("keep", existing.readText())
    }

    @Test
    fun failedProviderUriConversionDeletesTheCurrentStagedFile() {
        val existing = stagingDirectory().resolve("existing").apply { writeText("keep") }

        assertThrows(IllegalStateException::class.java) {
            MediaSharer.shareableUri(
                context,
                sourceFile("photo.jpg").toURI().toString(),
                uriForFile = { _, _, _ -> error("provider unavailable") },
            )
        }

        assertEquals(setOf("existing"), stagingDirectory().list()?.toSet())
        assertEquals("keep", existing.readText())
    }

    @Test
    fun secondGetUriFailureRemovesEarlierAndCurrentStaging() {
        val existing = stagingDirectory().resolve("existing").apply { writeText("keep") }
        var conversions = 0

        assertThrows(IllegalStateException::class.java) {
            MediaSharer.prepare(
                context,
                listOf(sourceFile("first.jpg").toURI().toString(), sourceFile("second.jpg").toURI().toString()),
                uriForFile = { context, authority, file ->
                    if (++conversions == 2) error("provider unavailable")
                    stagedContentUri(context, authority, file)
                },
            )
        }

        assertEquals(2, conversions)
        assertEquals(setOf("existing"), stagingDirectory().list()?.toSet())
        assertEquals("keep", existing.readText())
    }

    @Test
    fun failedLaunchRemovesAllNewStagedFilesButRetainsEarlierFiles() {
        val existing = stagingDirectory().resolve("existing").apply { writeText("keep") }
        val failingContext = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent): Unit =
                throw ActivityNotFoundException("chooser launch rejected")
        }

        MediaSharer.share(
            failingContext,
            listOf(
                sourceFile("first.jpg").toURI().toString(),
                sourceFile("second.jpg").toURI().toString(),
            ),
            ::stagedContentUri,
        )

        assertEquals(setOf("existing"), stagingDirectory().list()?.toSet())
        assertEquals("keep", existing.readText())
    }

    @Test
    fun cancelledLaunchAlsoRollsBackStaging() {
        val existing = stagingDirectory().resolve("existing").apply { writeText("keep") }
        val cancellingContext = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent): Unit =
                throw kotlinx.coroutines.CancellationException("cancelled")
        }

        MediaSharer.share(
            cancellingContext,
            listOf(sourceFile("photo.jpg").toURI().toString()),
            ::stagedContentUri,
        )

        assertEquals(setOf("existing"), stagingDirectory().list()?.toSet())
        assertEquals("keep", existing.readText())
    }

    @Test
    fun successfulLaunchKeepsStagedBytesAvailableToTheReceiver() {
        val source = sourceFile("photo.jpg")
        var received: Intent? = null
        val launch = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent) { received = intent }
        }

        MediaSharer.share(launch, listOf(source.toURI().toString()), ::stagedContentUri)

        @Suppress("DEPRECATION")
        val shared = checkNotNull(
            received?.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent,
        )
        @Suppress("DEPRECATION")
        val stream = checkNotNull(shared.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        checkNotNull(shared.clipData).getItemAt(0).uri.let {
            assertEquals(stream, it)
        }
        assertEquals(1, shared.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals("content", stream.scheme)
        val staged = stagingDirectory().listFiles().orEmpty().single()
        assertFalse(staged.isDirectory)
        assertTrue(staged.readBytes().contentEquals(source.readBytes()))
    }

    private fun stagedContentUri(context: Context, authority: String, file: File): Uri =
        Uri.fromParts("content", "$authority/staged/${file.name}", null)

    private fun sourceFile(name: String): File =
        File.createTempFile(name.substringBefore('.'), ".${name.substringAfterLast('.')}", context.cacheDir)
            .apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }

    private fun stagingDirectory(): File =
        File(context.cacheDir, "gallery_share").apply { mkdirs() }


    private open class MimeProvider : ContentProvider() {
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
