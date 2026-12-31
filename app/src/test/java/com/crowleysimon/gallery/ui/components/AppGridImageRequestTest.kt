package com.crowleysimon.gallery.ui.components

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.size.Size
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppGridImageRequestTest {
    @Test
    fun tileRequestUsesFixedPixelSizeAndStableMemoryCacheKey() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = "content://media/external/images/media/42"

        val request = galleryGridTileImageRequest(context, uri, tilePx = 358)

        assertEquals(uri, request.data)
        assertEquals("gallery-grid:$uri:358", request.memoryCacheKey)
        assertEquals(Size(358, 358), request.sizeResolver.size())
    }

    @Test
    fun tilePixelSizeSubtractsSpacingBetweenColumns() {
        assertEquals(357, galleryGridTilePx(screenWidthPx = 1080, columns = 3, gapPx = 4))
        assertEquals(1080, galleryGridTilePx(screenWidthPx = 1080, columns = 1, gapPx = 4))
        assertEquals(1, galleryGridTilePx(screenWidthPx = 10, columns = 3, gapPx = 100))
    }
}
