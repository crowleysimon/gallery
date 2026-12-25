package com.crowleysimon.gallery.testing.robots.permission

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.GalleryRoot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.rules.TestRule

/** Owns first-run, denied, and granted access interactions on the v2 activity owner. */
class PermissionPromptRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    fun setRoot(
        access: AccessState,
        asked: Boolean,
        initialTab: RootTab = RootTab.PHOTOS,
        onRequest: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onExit: () -> Unit = {},
    ) {
        setRoot(
            navigator = Navigator(listOf(Screen.Root(initialTab))),
            access = { access },
            asked = asked,
            onRequest = onRequest,
            onOpenSettings = onOpenSettings,
            onExit = onExit,
        )
    }

    /** Uses the same live mutable access state as the recovery-from-settings scenario. */
    fun setRoot(access: State<AccessState>) {
        setRoot(
            navigator = Navigator(),
            access = { access.value },
            asked = true,
            onRequest = {},
            onOpenSettings = {},
            onExit = {},
        )
    }

    private fun setRoot(
        navigator: Navigator,
        access: () -> AccessState,
        asked: Boolean,
        onRequest: () -> Unit,
        onOpenSettings: () -> Unit,
        onExit: () -> Unit,
    ) {
        setContent {
            GalleryTheme {
                GalleryRoot(
                    navigator = navigator,
                    controller = remember(navigator) { AppController(navigator) },
                    access = access(),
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

    /** Delivers Back through the existing ComponentActivity owner. */
    fun exitPermissionRoot() = harness.pressBack()

    fun pressCenterOnPermissionScreen() = keyInput(listOf(Key.DirectionCenter), PERMISSION_SCREEN)

    fun clickHint(hint: String) = clickTag("hint-$hint")

    fun assertHintExists(hint: String) = assertTagExists("hint-$hint")

    fun assertHintDisplayed(hint: String) = assertTagDisplayed("hint-$hint")

    fun assertHintAbsent(hint: String) = assertTagAbsent("hint-$hint")

    fun assertFirstRunDisplayed() = assertTextDisplayed("Gallery needs your photos and videos")

    fun assertDeniedDisplayed() = assertTextDisplayed("Access is turned off")

    fun assertPermissionScreenDisplayed() = assertTagDisplayed(PERMISSION_SCREEN)

    fun assertPermissionScreenAbsent() = assertTagAbsent(PERMISSION_SCREEN)

    fun assertPhotosContentDisplayed() = assertTagDisplayed("photos-content")

    fun assertAlbumsContentDisplayed() = assertTagDisplayed("albums-content")

    fun assertSelectedItemsBannerAbsent() = assertTextAbsent("Showing selected items")

    private companion object {
        const val PERMISSION_SCREEN = "permission-screen"
    }
}
