package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.di.VideoModule
import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayerFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/**
 * JVM flow tests never play real media; the fake records transport calls and
 * keeps the viewer's state flow deterministic. Every other viewer dependency
 * (repository, favorites, settings, delete coordinator) stays real.
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [VideoModule::class],
)
object TestVideoModule {
    @Provides
    @Singleton
    fun provideVideoPlayerFactory(): VideoPlayerFactory = FlowTestLibrary.videoPlayers
}
