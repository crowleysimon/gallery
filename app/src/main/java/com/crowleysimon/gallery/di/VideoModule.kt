package com.crowleysimon.gallery.di

import com.crowleysimon.gallery.ui.screens.viewer.ExoVideoPlayerFactory
import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayerFactory
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class VideoModule {
    @Binds
    abstract fun bindVideoPlayerFactory(factory: ExoVideoPlayerFactory): VideoPlayerFactory
}
