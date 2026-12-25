package com.crowleysimon.gallery.testing.robots.favorites

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesCallbacks
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesScreen
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesUiState
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.rules.TestRule

/** Owns Favorites screen lookup, focus and native-key/click mechanics. */
class FavoritesRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    fun showScreen(
        state: () -> FavoritesUiState,
        callbacks: FavoritesCallbacks,
        entryFocus: RootEntryFocus = RootEntryFocus.Content,
        controller: AppController? = null,
    ) {
        setContent {
            CompositionLocalProvider(LocalRootEntryFocus provides entryFocus) {
                GalleryTheme {
                    FavoritesScreen(
                        state = state(),
                        callbacks = callbacks,
                        controller = controller,
                    )
                }
            }
        }
        waitForIdle()
    }

    fun assertHeaderDisplayed() = assertFirstTextDisplayed("Favorites")

    fun assertItemCountDisplayed(text: String) = assertTextDisplayed(text, substring = true)

    fun assertFavoriteBadgeCount(expected: Int) {
        assertEquals(expected, tagCount("favorite-badge", useUnmergedTree = true))
    }

    fun assertMediaImageDisplayed(name: String) = harness.assertDescriptionDisplayed(name)

    fun assertAreaFocused(area: FavoritesArea) = assertTagFocused(area.tag)

    fun assertAreaDisplayed(area: FavoritesArea) = assertTagDisplayed(area.tag)

    fun assertAreaAbsent(area: FavoritesArea) = assertTagAbsent(area.tag)

    fun press(area: FavoritesArea, input: FavoritesInput) {
        val key = when (input) {
            FavoritesInput.Up -> Key.DirectionUp
            FavoritesInput.Down -> Key.DirectionDown
            FavoritesInput.Confirm -> Key.DirectionCenter
            FavoritesInput.Call -> Key.Call
            FavoritesInput.Actions -> Key.Multiply
            FavoritesInput.Search -> Key.Pound
        }
        keyInput(listOf(key), area.tag)
    }

    fun click(area: FavoritesArea) = clickTag(area.tag)

    fun assertHintExists(hint: FavoritesHint) = assertTagExists("hint-${hint.key}")

    fun assertHintAbsent(hint: FavoritesHint) = assertTagAbsent("hint-${hint.key}")

    fun clickHint(hint: FavoritesHint) = clickTag("hint-${hint.key}")

    fun assertSlideshowLabelExists() = assertTextExists("Slideshow")

    fun assertEmptyMessageDisplayed() = assertTextDisplayed("No favorites to show")
}

enum class FavoritesArea(internal val tag: String) {
    Grid("favorites-grid"),
    Tabs("tab-strip"),
    PartialBanner("partial-banner"),
    Empty("favorites-empty"),
    LoadingGrid("favorites-grid-loading"),
}

enum class FavoritesInput {
    Up,
    Down,
    Confirm,
    Call,
    Actions,
    Search,
}

enum class FavoritesHint(internal val key: String) {
    Ok("OK"),
    Call("Call"),
    Actions("*"),
    Search("#"),
    Up("▲"),
    Back("Back"),
    Down("▼"),
}
