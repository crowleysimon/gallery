package com.crowleysimon.gallery.di

import com.crowleysimon.gallery.data.AndroidMediaStoreSource
import com.crowleysimon.gallery.data.DefaultMediaRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaStoreSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaModule {
    @Binds
    abstract fun bindMediaStoreSource(source: AndroidMediaStoreSource): MediaStoreSource

    @Binds
    abstract fun bindMediaRepository(repository: DefaultMediaRepository): MediaRepository
}
