package com.crowleysimon.gallery.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.crowleysimon.gallery.data.AndroidExifReader
import com.crowleysimon.gallery.data.AndroidMediaDeleter
import com.crowleysimon.gallery.data.ExifReader
import com.crowleysimon.gallery.data.MediaDeleter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
        context.preferencesDataStoreFile("gallery")
    }

    @Provides
    @Singleton
    fun provideMediaDeleter(implementation: AndroidMediaDeleter): MediaDeleter = implementation

    @Provides
    @Singleton
    fun provideExifReader(implementation: AndroidExifReader): ExifReader = implementation
}
