package com.crowleysimon.gallery.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.screens.search.SearchCallbacks
import com.crowleysimon.gallery.ui.screens.search.SearchScreen
import com.crowleysimon.gallery.ui.screens.search.SearchUiState
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The hint bar owns the bottom inset, including the IME. A screen that also
 * applies `imePadding()` to its root lifts the whole screen (and the bar node)
 * above the app root, so the emulator contract sees a floating bar at
 * `[0,748][640,818]` instead of a bottom-pinned `[0,748][640,960]`.
 *
 * This injects a navigation-bar and IME inset and fails if a screen adds its
 * own IME padding on top of the [com.crowleysimon.family.ui.components.HintBar]
 * inset handling.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HintBarEdgeToEdgeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val controller = AppController(Navigator())

    @Composable
    private fun withSystemInsets(content: @Composable () -> Unit) {
        DeviceConfigurationOverride(
            DeviceConfigurationOverride.OverriddenWindowInsets(
                WindowInsetsCompat.Builder()
                    .setInsets(
                        WindowInsetsCompat.Type.navigationBars(),
                        Insets.of(0, 0, 0, 96),
                    )
                    .setInsets(
                        WindowInsetsCompat.Type.ime(),
                        Insets.of(0, 0, 0, 240),
                    )
                    .build(),
            ),
        ) {
            GalleryTheme(content = { content() })
        }
    }

    private fun assertHintBarPinnedToRootBottom() {
        // DeviceConfigurationOverride exposes the host and content roots; either
        // carries the same full-window bounds.
        val root = composeRule.onAllNodes(isRoot())[0].getUnclippedBoundsInRoot()
        val bar = composeRule.onNodeWithTag("hint-bar").getUnclippedBoundsInRoot()

        assertEquals("hint bar must span the app width", root.left.value, bar.left.value, 0.5f)
        assertEquals("hint bar must span the app width", root.right.value, bar.right.value, 0.5f)
        assertEquals(
            "hint bar must stay pinned to the app root while the IME inset shows",
            root.bottom.value,
            bar.bottom.value,
            0.5f,
        )
    }

    @Test
    fun searchHintBarStaysPinnedToTheRootWithTheImeInsetShowing() {
        composeRule.setContent {
            withSystemInsets {
                SearchScreen(
                    state = SearchUiState(),
                    callbacks = SearchCallbacks(
                        onQueryChange = {},
                        onOpenResult = {},
                        onDetails = {},
                        onClose = {},
                    ),
                    controller = controller,
                )
            }
        }
        composeRule.waitForIdle()

        assertHintBarPinnedToRootBottom()
    }
}
