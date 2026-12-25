package com.crowleysimon.gallery.testing.robots.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.nav.ActionsSource
import com.crowleysimon.gallery.ui.screens.actions.ActionsCallbacks
import com.crowleysimon.gallery.ui.screens.actions.ActionsRoute
import com.crowleysimon.gallery.ui.screens.actions.ActionsScreen
import com.crowleysimon.gallery.ui.screens.actions.ActionsUiState
import com.crowleysimon.gallery.ui.screens.actions.ActionsViewModel
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.rules.TestRule

/** Owns Actions menu content, lookup and native-key interaction mechanics. */
class ActionsRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    fun showScreen(
        state: ActionsUiState,
        callbacks: ActionsCallbacks,
        allowSelect: Boolean = true,
        allowSortFilter: Boolean = true,
    ) {
        show {
            ActionsScreen(
                state = state,
                callbacks = callbacks,
                allowSelect = allowSelect,
                allowSortFilter = allowSortFilter,
            )
        }
        waitForIdle()
    }

    fun showRoute(
        source: ActionsSource,
        onShare: (List<String>) -> Unit,
        onDelete: (List<String>) -> Unit,
        onDetails: (String) -> Unit,
        onClose: () -> Unit,
        onSlideshow: (String) -> Unit = {},
        onSortFilter: () -> Unit = {},
        onSettings: () -> Unit = {},
        viewModel: ActionsViewModel,
    ) {
        show {
            ActionsRoute(
                source = source,
                onShare = onShare,
                onDelete = onDelete,
                onDetails = onDetails,
                onClose = onClose,
                onSlideshow = onSlideshow,
                onSortFilter = onSortFilter,
                onSettings = onSettings,
                viewModel = viewModel,
            )
        }
    }

    fun assertMenuFocused() = assertTagFocused(ACTIONS_LIST)

    fun assertActionsDisplayed(vararg labels: String) {
        labels.forEach(::assertActionDisplayed)
    }

    fun assertActionsAbsent(vararg labels: String) {
        labels.forEach(::assertActionAbsent)
    }

    fun pressShortcut(shortcut: Int) {
        val key = when (shortcut) {
            1 -> Key.One
            2 -> Key.Two
            3 -> Key.Three
            4 -> Key.Four
            5 -> Key.Five
            6 -> Key.Six
            7 -> Key.Seven
            8 -> Key.Eight
            else -> throw IllegalArgumentException("Unsupported Actions shortcut: $shortcut")
        }
        keyInput(listOf(key), ACTIONS_LIST)
    }

    fun confirmSelectedAction() = keyInput(listOf(Key.DirectionCenter), ACTIONS_LIST)

    fun assertNoHintBar() = assertTagAbsent(HINT_BAR)

    fun back() = harness.pressBack()

    private fun assertActionDisplayed(label: String) = assertTextDisplayed(label)

    private fun assertActionAbsent(label: String) = assertTextAbsent(label)

    private fun show(content: @Composable () -> Unit) {
        setContent {
            GalleryTheme(content = content)
        }
    }
}

private const val ACTIONS_LIST = "actions-list"
private const val HINT_BAR = "hint-bar"
