package com.crowleysimon.gallery.ui

import androidx.compose.runtime.mutableStateOf
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.testing.robots.permission.PermissionPromptRobot
import com.crowleysimon.gallery.ui.nav.RootTab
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
    val permission = PermissionPromptRobot()

    private fun setRoot(
        access: AccessState,
        asked: Boolean,
        initialTab: RootTab = RootTab.PHOTOS,
        onRequest: () -> Unit = {},
        onOpenSettings: () -> Unit = {},
        onExit: () -> Unit = {},
    ) {
        permission.setRoot(
            access = access,
            asked = asked,
            initialTab = initialTab,
            onRequest = onRequest,
            onOpenSettings = onOpenSettings,
            onExit = onExit,
        )
    }

    @Test
    fun notRequestedShowsOnboardingAndOkRequestsAccess() {
        var requested = 0
        setRoot(AccessState.NotRequested, asked = false, onRequest = { requested++ })

        permission.assertFirstRunDisplayed()
        permission.pressCenterOnPermissionScreen()

        permission.runOnIdle { assertEquals(1, requested) }

        permission.clickHint("Call")
        permission.runOnIdle { assertEquals(2, requested) }
        permission.assertHintExists("OK")
        permission.assertHintAbsent("Back")
    }

    @Test
    fun deniedShowsOpenSettingsAndOkOpensSettings() {
        var opened = 0
        setRoot(AccessState.Denied, asked = true, onOpenSettings = { opened++ })

        permission.assertDeniedDisplayed()
        permission.assertHintDisplayed("OK")
        permission.pressCenterOnPermissionScreen()

        permission.runOnIdle { assertEquals(1, opened) }

        permission.clickHint("Call")
        permission.runOnIdle { assertEquals(2, opened) }
    }

    @Test
    fun backExitsThePermissionRoot() {
        var exits = 0
        setRoot(AccessState.NotRequested, asked = false, onExit = { exits++ })

        permission.assertHintAbsent("Back")
        permission.exitPermissionRoot()
        permission.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun partialStillReachesTheRootTabs() {
        setRoot(AccessState.Partial, asked = true, initialTab = RootTab.ALBUMS)

        permission.assertAlbumsContentDisplayed()
        permission.assertPermissionScreenAbsent()
    }

    @Test
    fun fullRendersThePhotosRootWithoutTheBanner() {
        setRoot(AccessState.Full, asked = true)

        permission.assertPhotosContentDisplayed()
        permission.assertSelectedItemsBannerAbsent()
    }

    @Test
    fun revokingAccessWhileComposedRoutesToThePermissionScreen() {
        val access = mutableStateOf<AccessState>(AccessState.Full)
        permission.setRoot(access)

        permission.assertPhotosContentDisplayed()
        permission.runOnIdle { access.value = AccessState.Denied }

        permission.assertPermissionScreenDisplayed()
        permission.assertDeniedDisplayed()
    }
}
