package com.crowleysimon.gallery.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidMediaStoreSourceTest {
    @Test
    fun foreignDocumentUriIsNotMisclassifiedFromItsPath() {
        val source = AndroidMediaStoreSource(ApplicationProvider.getApplicationContext<Context>())

        // The viewer supplies verified MIME/display-name metadata. Treating
        // this document as a library image would override that metadata and,
        // for a video document, even choose the wrong player.
        assertEquals(
            MediaResult.ConfirmedMissing,
            source.item("content://com.android.providers.media.documents/document/image%3A42"),
        )
    }
}
