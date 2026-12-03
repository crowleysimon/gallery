package com.crowleysimon.gallery.ui.screens.search

import androidx.activity.ComponentActivity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchRouteTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun closingTheRouteClearsTheQueryAndSavedState() = runTest(main.testDispatcher) {
        val file = File(temp.root, "settings-${UUID.randomUUID()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(main.testDispatcher + Job()),
        ) { file }
        val settings = SettingsStore(dataStore)
        val handle = SavedStateHandle()
        val viewModel = SearchViewModel(
            repository = FakeMediaRepository(listOf(galleryItem(0, name = "Beach.jpg"))),
            settings = settings,
            ioDispatcher = main.testDispatcher,
            savedStateHandle = handle,
        )
        viewModel.onQueryChange("beach")
        advanceUntilIdle()
        assertEquals("beach", viewModel.state.value.query)

        var closed = 0
        composeRule.setContent {
            GalleryTheme {
                SearchRoute(
                    onClose = { closed++ },
                    onOpen = { _, _ -> },
                    onDetails = {},
                    controller = null,
                    viewModel = viewModel,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        advanceUntilIdle()

        assertEquals(1, closed)
        assertEquals("", viewModel.state.value.query)
        assertNull(handle.get<String>(SearchViewModel.KEY_QUERY))
    }
}
