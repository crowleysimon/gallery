package com.crowleysimon.gallery.ui.screens.actions

import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActionsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val item = galleryItem(0, name = "Beach.jpg")
    private var favorite = false
    private var toggleCalls = 0
    private var closeCalls = 0
    private val shares = mutableListOf<List<String>>()
    private val deletes = mutableListOf<List<String>>()
    private val details = mutableListOf<String>()
    private val selects = mutableListOf<String>()
    private val slideshows = mutableListOf<String>()
    private var sortFilterCalls = 0
    private var settingsCalls = 0

    private fun setScreen(
        items: List<MediaItem> = listOf(item),
        loading: Boolean = false,
        isFavorite: Boolean = favorite,
        allowSelect: Boolean = true,
        allowSortFilter: Boolean = true,
        requestedCount: Int = if (items.isEmpty()) 0 else items.size,
    ) {
        favorite = isFavorite
        composeRule.setContent {
            GalleryTheme {
                ActionsScreen(
                    state = ActionsUiState(
                        items = items,
                        favorite = favorite,
                        loading = loading,
                        requestedCount = requestedCount,
                    ),
                    allowSortFilter = allowSortFilter,
                    callbacks = ActionsCallbacks(
                        onToggleFavorite = { toggleCalls++ },
                        onShare = { shares += it },
                        onDelete = { deletes += it },
                        onDetails = { details += it },
                        onSelect = { selects += it },
                        onSlideshow = { slideshows += it },
                        onSortFilter = { sortFilterCalls++ },
                        onSettings = { settingsCalls++ },
                        onClose = { closeCalls++ },
                    ),
                    allowSelect = allowSelect,
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun aSinglePhotoOffersAllEightNumberedActions() {
        setScreen()

        composeRule.onNodeWithTag("actions-list").assertIsFocused()
        composeRule.onNodeWithText("1 Slideshow").assertIsDisplayed()
        composeRule.onNodeWithText("2 Favorite").assertIsDisplayed()
        composeRule.onNodeWithText("3 Share").assertIsDisplayed()
        composeRule.onNodeWithText("4 Delete").assertIsDisplayed()
        composeRule.onNodeWithText("5 Details").assertIsDisplayed()
        composeRule.onNodeWithText("6 Select").assertIsDisplayed()
        composeRule.onNodeWithText("7 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("8 Settings").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
    }

    @Test
    fun aFavoriteItemFlipsTheSecondLabel() {
        setScreen(isFavorite = true)

        composeRule.onNodeWithText("2 Unfavorite").assertIsDisplayed()
        composeRule.onNodeWithText("1 Slideshow").assertIsDisplayed()
    }

    @Test
    fun numberShortcutsAndOkRunTheAction() {
        setScreen()

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Two) }
        composeRule.runOnIdle { assertEquals(1, toggleCalls) }

        // Re-composition keeps the second row selected; OK repeats the action.
        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(2, toggleCalls) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Three) }
        composeRule.runOnIdle { assertEquals(listOf(listOf(item.uri)), shares) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Four) }
        composeRule.runOnIdle { assertEquals(listOf(listOf(item.uri)), deletes) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Five) }
        composeRule.runOnIdle { assertEquals(listOf(item.uri), details) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Six) }
        composeRule.runOnIdle { assertEquals(listOf(item.uri), selects) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Seven) }
        composeRule.runOnIdle { assertEquals(1, sortFilterCalls) }

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Eight) }
        composeRule.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun slideshowRunsForASinglePhotoAndIsNumberedFirst() {
        setScreen()

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.One) }

        composeRule.runOnIdle { assertEquals(listOf(item.uri), slideshows) }
    }

    @Test
    fun aVideoOmitsSlideshowAndKeepsTheNumberedOrder() {
        val video = galleryItem(1, name = "Clip.mp4", type = MediaType.VIDEO)
        setScreen(items = listOf(video))

        composeRule.onNodeWithText("1 Favorite").assertIsDisplayed()
        composeRule.onNodeWithText("2 Share").assertIsDisplayed()
        composeRule.onNodeWithText("6 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("7 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Slideshow").assertDoesNotExist()
    }

    @Test
    fun albumAndFavoritesSourcesOmitSelect() {
        setScreen(allowSelect = false)

        composeRule.onNodeWithText("1 Slideshow").assertIsDisplayed()
        composeRule.onNodeWithText("5 Details").assertIsDisplayed()
        composeRule.onNodeWithText("6 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("7 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Select").assertDoesNotExist()
        composeRule.onNodeWithText("8").assertDoesNotExist()
    }

    @Test
    fun multipleItemsOfferShareDeleteAndTheGlobalSettingsEntries() {
        val other = galleryItem(1)
        setScreen(items = listOf(item, other))

        composeRule.onNodeWithText("1 Share").assertIsDisplayed()
        composeRule.onNodeWithText("2 Delete").assertIsDisplayed()
        composeRule.onNodeWithText("3 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("4 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Slideshow").assertDoesNotExist()
        composeRule.onNodeWithText("Details").assertDoesNotExist()
        composeRule.onNodeWithText("Select").assertDoesNotExist()

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.One) }
        composeRule.runOnIdle {
            assertEquals(listOf(listOf(item.uri, other.uri)), shares)
        }
    }

    @Test
    fun aVanishedItemShowsAnHonestMessageAlongsideTheGlobalRoutes() {
        setScreen(items = emptyList(), requestedCount = 1)

        composeRule.onNodeWithText("This item is no longer available").assertIsDisplayed()
        // The dead item rows are gone, but Settings stays reachable so the
        // menu is not a trap.
        composeRule.onNodeWithText("1 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("2 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Share").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
        composeRule.onNodeWithText("Details").assertDoesNotExist()
        composeRule.onNodeWithText("Favorite").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
    }

    @Test
    fun anEmptyLibraryMenuOffersSortFilterAndSettingsOnly() {
        setScreen(items = emptyList())

        composeRule.onNodeWithText("1 Sort & filter").assertIsDisplayed()
        composeRule.onNodeWithText("2 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Share").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
        composeRule.onNodeWithText("Details").assertDoesNotExist()
        composeRule.onNodeWithText("Favorite").assertDoesNotExist()
        composeRule.onNodeWithText("Slideshow").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()

        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.One) }
        composeRule.runOnIdle { assertEquals(1, sortFilterCalls) }
        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.Two) }
        composeRule.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun favoritesHideTheDeadSortAndFilterRow() {
        setScreen(allowSortFilter = false)

        composeRule.onNodeWithText("Sort & filter").assertDoesNotExist()
        composeRule.onNodeWithText("7 Settings").assertIsDisplayed()
    }

    @Test
    fun anEmptyFavoritesMenuStillReachesSettings() {
        setScreen(items = emptyList(), allowSortFilter = false)

        composeRule.onNodeWithText("1 Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Sort & filter").assertDoesNotExist()
        composeRule.onNodeWithTag("actions-list").performKeyInput { pressKey(Key.One) }
        composeRule.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
        assertTrue(details.isEmpty())
        composeRule.onNodeWithTag("hint-bar").assertDoesNotExist()
    }
}
