package com.crowleysimon.gallery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The root branches each tab onto the slot the activity supplies. The tabs
 * themselves own their headers, strips, focus paths and hint bars, so this test
 * only proves the slot routing and the saveable root scoping.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RootShellTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navigator: Navigator
    private lateinit var controller: AppController

    private fun setRoot(initialTab: RootTab) {
        navigator = Navigator(listOf(Screen.Root(initialTab)))
        controller = AppController(navigator)
        composeRule.setContent {
            GalleryTheme {
                GalleryRoot(
                    navigator = navigator,
                    controller = controller,
                    access = AccessState.Full,
                    permissionAsked = true,
                    onRequestAccess = {},
                    onOpenSettings = {},
                    onExit = {},
                    onShare = {},
                    onDelete = {},
                    photosContent = { RootStub("photos-content") },
                    albumsContent = { RootStub("albums-content") },
                    favoritesContent = { RootStub("favorites-content") },
                )
            }
        }
    }

    @Test
    fun eachRootTabComposesItsOwnSlot() {
        setRoot(RootTab.ALBUMS)

        composeRule.onNodeWithTag("albums-content").assertIsDisplayed()
        composeRule.onNodeWithTag("photos-content").assertDoesNotExist()
        composeRule.onNodeWithTag("favorites-content").assertDoesNotExist()
    }

    @Test
    fun switchingTabsReplacesTheRootAndComposesTheNewSlot() {
        setRoot(RootTab.ALBUMS)

        composeRule.runOnIdle { navigator.replaceTop(Screen.Root(RootTab.FAVORITES)) }
        composeRule.onNodeWithTag("favorites-content").assertIsDisplayed()
        composeRule.onNodeWithTag("albums-content").assertDoesNotExist()

        composeRule.runOnIdle { navigator.replaceTop(Screen.Root(RootTab.PHOTOS)) }
        composeRule.onNodeWithTag("photos-content").assertIsDisplayed()
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun poppedNonRootStateIsEvictedWhileRootTabStateIsKept() {
        val holder = RecordingStateHolder()
        val details = Screen.Details("content://media/external/images/media/1")
        val album = Screen.Album("camera")

        evictScreenState(holder, details)
        evictScreenState(holder, album)
        // A root tab switch is replaceTop, not a pop: its scroll/focus state
        // must survive going away and coming back.
        evictScreenState(holder, Screen.Root(RootTab.PHOTOS))

        assertEquals(listOf(details.saveKey(), album.saveKey()), holder.removed)
    }

    @Test
    fun galleryRootInstallsTheNavigatorEvictionHook() {
        setRoot(RootTab.PHOTOS)

        assertTrue(navigator.onScreenRemoved != null)
    }

    @Test
    fun aRealSaveableHolderForgetsPoppedScreensButKeepsRootTabState() {
        lateinit var holder: SaveableStateHolder
        var showRoot by mutableStateOf(true)
        var showDetails by mutableStateOf(true)

        composeRule.setContent {
            holder = rememberSaveableStateHolder()
            GalleryTheme {
                Column {
                    if (showRoot) {
                        holder.SaveableStateProvider(Screen.Root(RootTab.PHOTOS).saveKey()) {
                            CounterProbe(tag = "root-state")
                        }
                    }
                    if (showDetails) {
                        holder.SaveableStateProvider(
                            Screen.Details("content://media/external/images/media/1").saveKey(),
                        ) {
                            CounterProbe(tag = "details-state")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("root-state").performClick()
        composeRule.onNodeWithTag("details-state").performClick()
        composeRule.onNodeWithTag("details-state").performClick()
        composeRule.onNodeWithTag("root-state").assertTextEquals("1")
        composeRule.onNodeWithTag("details-state").assertTextEquals("2")

        showRoot = false
        showDetails = false
        composeRule.waitForIdle()
        evictScreenState(
            holder,
            Screen.Details("content://media/external/images/media/1"),
        )

        showRoot = true
        showDetails = true
        composeRule.waitForIdle()

        // The root tab was replaced, not popped, so its state returns.
        composeRule.onNodeWithTag("root-state").assertTextEquals("1")
        // The popped Details route starts clean.
        composeRule.onNodeWithTag("details-state").assertTextEquals("0")
    }

    @Composable
    private fun RootStub(tag: String) {
        Box(modifier = Modifier.fillMaxSize().testTag(tag))
    }

    @Composable
    private fun CounterProbe(tag: String) {
        var value by rememberSaveable { mutableIntStateOf(0) }
        Button(
            onClick = { value++ },
            modifier = Modifier.testTag(tag),
        ) {
            Text(text = value.toString())
        }
    }

    private class RecordingStateHolder : SaveableStateHolder {
        val removed = mutableListOf<Any>()

        @Composable
        override fun SaveableStateProvider(key: Any, content: @Composable () -> Unit) {
            content()
        }

        override fun removeState(key: Any) {
            removed += key
        }
    }
}
