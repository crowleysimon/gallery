package com.crowleysimon.gallery.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaSharerFileTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun resetProviderRootCache() {
        // Robolectric recreates cacheDir for each sandbox. FileProvider's
        // process-wide authority cache must not retain another sandbox's root.
        FileProvider::class.java.getDeclaredField("sCache").apply {
            isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val roots = get(null) as HashMap<String, *>
            synchronized(roots) { roots.clear() }
        }
    }

    @Test
    fun inboundImageAndVideoFilesBecomeReadableProviderGrants() {
        val authority = "${context.packageName}.gallery-share"
        // The merged app manifest registers the real GalleryFileProvider for Robolectric.
        val image = File(context.cacheDir, "in/photo.jpg").apply {
            parentFile?.mkdirs(); writeText("image")
        }
        val video = File(context.cacheDir, "in/clip.mp4").apply { writeText("video") }
        val input = listOf(image.toURI().toString(), video.toURI().toString())

        assertEquals("image/jpeg", MediaSharer.mimeType(context, listOf(input[0])))
        assertEquals("video/mp4", MediaSharer.mimeType(context, listOf(input[1])))
        assertEquals("*/*", MediaSharer.mimeType(context, input))
        val intent = MediaSharer.intentFor(context, input, "*/*")
        @Suppress("DEPRECATION")
        val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        assertEquals(2, streams.size)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,
            intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        streams.forEachIndexed { index, uri ->
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.gallery-share", uri.authority)
            assertFalse(uri.toString().startsWith("file:"))
            assertEquals(uri, intent.clipData?.getItemAt(index)?.uri)
            assertTrue(uri.encodedPath.orEmpty().contains("gallery_share"))
            context.contentResolver.openInputStream(uri)!!.use {
                assertEquals(if (index == 0) "image" else "video", it.reader().readText())
            }
        }
    }
}
