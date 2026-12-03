package com.crowleysimon.gallery.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.SortOrder
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun defaultsMatchTheFamilyChoices() = runTest {
        val store = SettingsStore(newDataStore())

        assertEquals(3, store.gridColumns.first())
        assertEquals(SortOrder.NEWEST, store.sort.first())
        assertEquals(MediaFilter.ALL, store.filter.first())
        assertEquals(5, store.slideshowSeconds.first())
        assertEquals(HintBarStyle.FULL, store.hintBarStyle.first())
        assertEquals(false, store.permissionAsked.first())
    }

    @Test
    fun everySetterPersistsForAFreshStoreInstance() = runTest {
        val dataStore = newDataStore()
        val store = SettingsStore(dataStore)

        store.setGridColumns(2)
        store.setSort(SortOrder.NAME)
        store.setFilter(MediaFilter.VIDEOS)
        store.setSlideshowSeconds(10)
        store.setHintBarStyle(HintBarStyle.OFF)
        store.setPermissionAsked(true)

        val recreated = SettingsStore(dataStore)
        assertEquals(2, recreated.gridColumns.first())
        assertEquals(SortOrder.NAME, recreated.sort.first())
        assertEquals(MediaFilter.VIDEOS, recreated.filter.first())
        assertEquals(10, recreated.slideshowSeconds.first())
        assertEquals(HintBarStyle.OFF, recreated.hintBarStyle.first())
        assertEquals(true, recreated.permissionAsked.first())
    }

    private fun newDataStore(): DataStore<Preferences> {
        val file = File(temp.root, "gallery-${UUID.randomUUID()}.preferences_pb")
        return PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + Job()),
        ) { file }
    }
}
