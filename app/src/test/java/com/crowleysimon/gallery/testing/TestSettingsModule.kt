package com.crowleysimon.gallery.testing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.crowleysimon.gallery.data.ExifReader
import com.crowleysimon.gallery.data.MediaDeleter
import com.crowleysimon.gallery.di.DataModule
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.io.File
import java.util.UUID
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/**
 * Owns the real DataStore used by the flow tests.
 *
 * A file-backed `PreferenceDataStoreFactory` store is deliberately kept (the
 * family contract asks for a real DataStore on a unique file, not a fake).
 * Teardown cancels the store's scope and deletes that file, so the cache does
 * not accumulate one preferences file per test.
 */
class TestAppDataStore(context: Context) {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    private val file = context.cacheDir.resolve("gallery-flow-${UUID.randomUUID()}.preferences_pb")

    val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) {
        file
    }

    init {
        // Seeded synchronously before the provider returns, so the first
        // composition reads the same value the test rule asked for.
        runBlocking {
            store.edit { preferences ->
                preferences[PERMISSION_ASKED] = FlowTestConfig.permissionAsked
            }
        }
    }

    fun close() {
        job.cancel()
        // Unique per test, so leaving it behind would accumulate in the cache.
        // DataStore writes atomically through a sibling temp file.
        file.delete()
        File(file.parentFile, "${file.name}.tmp").delete()
    }

    private companion object {
        // Mirrors SettingsStore's private key. The test controls the same key
        // the production store reads; no production API is widened for this.
        val PERMISSION_ASKED = booleanPreferencesKey("permission_asked")
    }
}

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [DataModule::class],
)
object TestSettingsModule {
    @Provides
    @Singleton
    fun provideTestDataStore(@ApplicationContext context: Context): TestAppDataStore =
        TestAppDataStore(context)

    @Provides
    @Singleton
    fun provideDataStore(holder: TestAppDataStore): DataStore<Preferences> = holder.store

    @Provides
    @Singleton
    fun provideFakeMediaDeleter(): FakeMediaDeleter = FakeMediaDeleter()

    @Provides
    @Singleton
    fun provideMediaDeleter(deleter: FakeMediaDeleter): MediaDeleter = deleter

    @Provides
    @Singleton
    fun provideFakeExifReader(): FakeExifReader = FakeExifReader()

    @Provides
    @Singleton
    fun provideExifReader(reader: FakeExifReader): ExifReader = reader
}
