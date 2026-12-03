package com.crowleysimon.gallery.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferences
import com.crowleysimon.family.ui.prefs.FamilyPreferencesClient
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private object SettingsKeys {
    val gridColumns = intPreferencesKey("grid_columns")
    val sort = stringPreferencesKey("sort")
    val filter = stringPreferencesKey("filter")
    val slideshowSeconds = intPreferencesKey("slideshow_seconds")
    val hintBarStyle = stringPreferencesKey("hint_bar_style")
    val permissionAsked = booleanPreferencesKey("permission_asked")
}

@Singleton
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
    private val familyPreferences: Flow<FamilyPreferences?> = flowOf(null),
) {
    @Inject
    constructor(
        dataStore: DataStore<Preferences>,
        @ApplicationContext context: Context,
    ) : this(
        dataStore = dataStore,
        familyPreferences = FamilyPreferencesClient.observe(context),
    )

    private val preferences: Flow<Preferences> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    val isFamilyPreferencesAvailable: Flow<Boolean> = familyPreferences
        .map { it != null }
        .distinctUntilChanged()

    val gridColumns: Flow<Int> = preferences.map { it[SettingsKeys.gridColumns] ?: DEFAULT_GRID_COLUMNS }
        .distinctUntilChanged()

    val sort: Flow<SortOrder> = preferences.map {
        enumOrNull<SortOrder>(it[SettingsKeys.sort]) ?: DEFAULT_SORT
    }.distinctUntilChanged()

    val filter: Flow<MediaFilter> = preferences.map {
        enumOrNull<MediaFilter>(it[SettingsKeys.filter]) ?: DEFAULT_FILTER
    }.distinctUntilChanged()

    val slideshowSeconds: Flow<Int> = preferences.map {
        it[SettingsKeys.slideshowSeconds] ?: DEFAULT_SLIDESHOW_SECONDS
    }.distinctUntilChanged()

    val hintBarStyleOverride: Flow<HintBarStyle?> = preferences.map {
        enumOrNull<HintBarStyle>(it[SettingsKeys.hintBarStyle])
    }.distinctUntilChanged()

    val hintBarStyle: Flow<HintBarStyle> =
        combine(hintBarStyleOverride, familyPreferences) { local, family ->
            local ?: family?.hintBarStyle?.toLocal() ?: DEFAULT_HINT_BAR_STYLE
        }.distinctUntilChanged()

    val hasAppearanceOverride: Flow<Boolean> = hintBarStyleOverride
        .map { it != null }
        .distinctUntilChanged()

    val permissionAsked: Flow<Boolean> = preferences.map {
        it[SettingsKeys.permissionAsked] ?: false
    }.distinctUntilChanged()

    suspend fun setGridColumns(value: Int) {
        dataStore.edit { it[SettingsKeys.gridColumns] = value.coerceIn(2, 4) }
    }

    suspend fun setSort(value: SortOrder) {
        dataStore.edit { it[SettingsKeys.sort] = value.name }
    }

    suspend fun setFilter(value: MediaFilter) {
        dataStore.edit { it[SettingsKeys.filter] = value.name }
    }

    suspend fun setSlideshowSeconds(value: Int) {
        dataStore.edit { it[SettingsKeys.slideshowSeconds] = value }
    }

    suspend fun setHintBarStyle(value: HintBarStyle) {
        dataStore.edit { it[SettingsKeys.hintBarStyle] = value.name }
    }

    suspend fun clearHintBarStyleOverride() {
        dataStore.edit { it.remove(SettingsKeys.hintBarStyle) }
    }

    suspend fun clearAppearanceOverrides() {
        clearHintBarStyleOverride()
    }

    suspend fun setPermissionAsked(value: Boolean) {
        dataStore.edit { it[SettingsKeys.permissionAsked] = value }
    }

    private fun FamilyHintBarStyle.toLocal(): HintBarStyle = when (this) {
        FamilyHintBarStyle.DEFAULT -> HintBarStyle.FULL
        FamilyHintBarStyle.COMPACT -> HintBarStyle.COMPACT
        FamilyHintBarStyle.OFF -> HintBarStyle.OFF
    }

    private inline fun <reified T : Enum<T>> enumOrNull(value: String?): T? =
        value?.let { name -> enumValues<T>().firstOrNull { it.name == name } }

    companion object {
        const val DEFAULT_GRID_COLUMNS = 3
        val DEFAULT_SORT = SortOrder.NEWEST
        val DEFAULT_FILTER = MediaFilter.ALL
        const val DEFAULT_SLIDESHOW_SECONDS = 5
        val DEFAULT_HINT_BAR_STYLE = HintBarStyle.FULL
    }
}
