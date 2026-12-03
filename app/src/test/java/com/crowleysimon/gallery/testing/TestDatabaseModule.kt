package com.crowleysimon.gallery.testing

import android.content.Context
import androidx.room.Room
import com.crowleysimon.gallery.data.FavoriteDao
import com.crowleysimon.gallery.data.GalleryDatabase
import com.crowleysimon.gallery.di.DatabaseModule
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [DatabaseModule::class],
)
@Module
object TestDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GalleryDatabase =
        Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Provides
    fun provideFavoriteDao(database: GalleryDatabase): FavoriteDao = database.favoriteDao()
}
