package com.crowleysimon.gallery

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import dagger.hilt.android.HiltAndroidApp

/**
 * Provides one Coil singleton for the whole app. The video decoder is wired
 * explicitly rather than relying on service-loader registration: MediaStore
 * video URIs often have no file extension, and video tiles/album covers must
 * still decode.
 */
@HiltAndroidApp
class GalleryApplication : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
}
