package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.data.DefaultMediaRepository
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaStoreSource
import com.crowleysimon.gallery.di.MediaModule
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

/**
 * Keeps the production repository and replaces only the device boundary:
 * MediaStore reads come from the deterministic [FlowTestLibrary] source.
 *
 * [DefaultMediaRepository] is the same class the app binds, so windowing,
 * per-type merging, change debounce and search all run through real code.
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [MediaModule::class],
)
object TestMediaModule {
    @Provides
    @Singleton
    fun provideMediaStoreSource(): FakeMediaStoreSource = FlowTestLibrary.source

    @Provides
    @Singleton
    fun provideMediaRepository(source: FakeMediaStoreSource): MediaRepository =
        DefaultMediaRepository(source)
}
