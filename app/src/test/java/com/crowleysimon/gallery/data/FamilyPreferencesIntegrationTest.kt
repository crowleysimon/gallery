package com.crowleysimon.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.prefs.FamilyPreferencesClient
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.ui.screens.settings.SettingsViewModel
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyPreferencesIntegrationTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private fun newStore(context: Context, scope: CoroutineScope): SettingsStore =
        SettingsStore(
            dataStore = PreferenceDataStoreFactory.create(scope = scope) {
                File(context.cacheDir, "family-prefs-${UUID.randomUUID()}.preferences_pb")
            },
            familyPreferences = FamilyPreferencesClient.observe(context),
        )

    @Test
    fun fallsBackToFullHintBarWhenSettingsProviderIsAbsent() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = newStore(context, scope)
            assertEquals(HintBarStyle.FULL, store.hintBarStyle.first())
            assertNull(store.hintBarStyleOverride.first())
            assertFalse(store.isFamilyPreferencesAvailable.first())
            assertFalse(store.hasAppearanceOverride.first())

            store.setHintBarStyle(HintBarStyle.COMPACT)
            assertEquals(HintBarStyle.COMPACT, store.hintBarStyle.first())
            assertEquals(HintBarStyle.COMPACT, store.hintBarStyleOverride.first())
            assertTrue(store.hasAppearanceOverride.first())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reflectsFamilyProviderLiveAndGivesLocalOverridePrecedenceUntilCleared() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Robolectric.buildContentProvider(FakeFamilyPrefsProvider::class.java)
            .create(FamilyPreferencesContract.AUTHORITY)
        FakeFamilyPrefsProvider.theme = "DARK"
        FakeFamilyPrefsProvider.hint = "COMPACT"

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = newStore(context, scope)
        val accessStore = AccessStateStore().apply { update(AccessState.Full) }
        val viewModel = SettingsViewModel(settings = store, accessStore = accessStore)
        try {
            // Follows family provider when no local override is persisted.
            assertTrue(store.isFamilyPreferencesAvailable.first())
            assertEquals(HintBarStyle.COMPACT, store.hintBarStyle.first())
            assertFalse(store.hasAppearanceOverride.first())
            withTimeout(5_000) {
                assertEquals(
                    HintBarStyle.COMPACT,
                    viewModel.state.first { it.hintBarStyle == HintBarStyle.COMPACT }.hintBarStyle,
                )
            }
            assertFalse(viewModel.state.value.canFollowFamily)

            // Live reflection when Settings updates the provider.
            FakeFamilyPrefsProvider.hint = "OFF"
            context.contentResolver.notifyChange(FamilyPreferencesContract.CONTENT_URI, null)
            shadowOf(Looper.getMainLooper()).idle()
            withTimeout(5_000) {
                assertEquals(
                    HintBarStyle.OFF,
                    viewModel.state.first { it.hintBarStyle == HintBarStyle.OFF }.hintBarStyle,
                )
            }

            // Local override takes precedence over family value and enables "Follow family".
            viewModel.setHintBarStyle(HintBarStyle.FULL)
            withTimeout(5_000) {
                assertTrue(viewModel.state.first { it.canFollowFamily }.canFollowFamily)
            }
            assertEquals(HintBarStyle.FULL, store.hintBarStyle.first())
            assertEquals(HintBarStyle.FULL, store.hintBarStyleOverride.first())

            // Clearing override ("Follow family") returns to the live family provider value.
            viewModel.clearAppearanceOverrides()
            shadowOf(Looper.getMainLooper()).idle()
            withTimeout(5_000) {
                val state = viewModel.state.first {
                    it.hintBarStyle == HintBarStyle.OFF && !it.canFollowFamily
                }
                assertEquals(HintBarStyle.OFF, state.hintBarStyle)
                assertFalse(state.canFollowFamily)
            }
            assertNull(store.hintBarStyleOverride.first())
            assertFalse(store.hasAppearanceOverride.first())
        } finally {
            viewModel.viewModelScope.cancel()
            scope.cancel()
        }
    }

    class FakeFamilyPrefsProvider : ContentProvider() {
        companion object {
            var theme: String = "SYSTEM"
            var hint: String = "DEFAULT"
        }

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor = MatrixCursor(FamilyPreferencesContract.PROJECTION).apply {
            addRow(arrayOf(theme, hint))
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
