package com.crowleysimon.gallery.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setRoot(
        access: AccessState,
        asked: Boolean,
        initialTab: RootTab = RootTab.PHOTOS,
        onRequest: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onExit: () -> Unit = {},
    ) {
        val navigator = Navigator(listOf(Screen.Root(initialTab)))
        composeRule.setContent {
            GalleryTheme {
                GalleryRoot(
                    navigator = navigator,
                    controller = remember(navigator) { AppController(navigator) },
                    access = access,
                    permissionAsked = asked,
                    onRequestAccess = onRequest,
                    onOpenSettings = onOpenSettings,
                    onExit = onExit,
                    onShare = {},
                    onDelete = {},
                    photosContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("photos-content"))
                    },
                    albumsContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("albums-content"))
                    },
                    favoritesContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("favorites-content"))
                    },
                )
            }
        }
    }

    @Test
    fun notRequestedShowsOnboardingAndOkRequestsAccess() {
        var requested = 0
        setRoot(AccessState.NotRequested, asked = false, onRequest = { requested++ })

        composeRule.onNodeWithText("Gallery needs your photos and videos").assertIsDisplayed()
        composeRule.onNodeWithTag("permission-screen").performKeyInput {
            pressKey(Key.DirectionCenter)
        }

        composeRule.runOnIdle { assertEquals(1, requested) }

        composeRule.onNode(
            hasText("Continue") and hasAnyAncestor(hasTestTag("hint-Call")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("hint-Call").performClick()
        composeRule.runOnIdle { assertEquals(2, requested) }
        composeRule.onNode(
            hasText("Continue") and hasAnyAncestor(hasTestTag("hint-OK")),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }

    @Test
    fun deniedShowsOpenSettingsAndOkOpensSettings() {
        var opened = 0
        setRoot(AccessState.Denied, asked = true, onOpenSettings = { opened++ })

        composeRule.onNodeWithText("Access is turned off").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").assertIsDisplayed()
        composeRule.onNodeWithTag("permission-screen").performKeyInput {
            pressKey(Key.DirectionCenter)
        }

        composeRule.runOnIdle { assertEquals(1, opened) }

        composeRule.onNodeWithTag("hint-Call").performClick()
        composeRule.runOnIdle { assertEquals(2, opened) }
    }

    @Test
    fun backExitsThePermissionRoot() {
        var exits = 0
        setRoot(AccessState.NotRequested, asked = false, onExit = { exits++ })

        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun partialStillReachesTheRootTabs() {
        setRoot(AccessState.Partial, asked = true, initialTab = RootTab.ALBUMS)

        composeRule.onNodeWithTag("albums-content").assertIsDisplayed()
        composeRule.onNodeWithTag("permission-screen").assertDoesNotExist()
    }

    @Test
    fun fullRendersThePhotosRootWithoutTheBanner() {
        setRoot(AccessState.Full, asked = true)

        composeRule.onNodeWithTag("photos-content").assertIsDisplayed()
        composeRule.onNodeWithText("Showing selected items").assertDoesNotExist()
    }

    @Test
    fun revokingAccessWhileComposedRoutesToThePermissionScreen() {
        val navigator = Navigator()
        val access = mutableStateOf<AccessState>(AccessState.Full)
        composeRule.setContent {
            GalleryTheme {
                GalleryRoot(
                    navigator = navigator,
                    controller = remember(navigator) { AppController(navigator) },
                    access = access.value,
                    permissionAsked = true,
                    onRequestAccess = {},
                    onOpenSettings = {},
                    onExit = {},
                    onShare = {},
                    onDelete = {},
                    photosContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("photos-content"))
                    },
                    albumsContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("albums-content"))
                    },
                    favoritesContent = {
                        Box(modifier = Modifier.fillMaxSize().testTag("favorites-content"))
                    },
                )
            }
        }

        composeRule.onNodeWithTag("photos-content").assertIsDisplayed()
        composeRule.runOnIdle { access.value = AccessState.Denied }

        composeRule.onNodeWithTag("permission-screen").assertIsDisplayed()
        composeRule.onNodeWithText("Access is turned off").assertIsDisplayed()
    }
}
