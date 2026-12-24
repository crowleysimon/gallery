package com.crowleysimon.gallery.ui.screens.albums

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlbumContentsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val items = (0 until 6).map { galleryItem(it) }
    private var state by mutableStateOf(contentsState(items))
    private val activated = mutableListOf<MediaItem>()
    private val called = mutableListOf<MediaItem>()
    private val actions = mutableListOf<MediaItem>()
    private var backCalls = 0
    private var loadMoreCalls = 0
    private var searchCalls = 0

    private fun contentsState(
        items: List<MediaItem>,
        focusIndex: Int = 0,
    ) = AlbumContentsUiState(
        groups = listOf(GalleryGroup(title = null, items = items)),
        total = items.size,
        loading = false,
        focusUri = items.getOrNull(focusIndex)?.uri,
        columns = 3,
        favoriteUris = items.map { it.uri }.toSet(),
        title = "Camera",
    )

    private fun setScreen(
        initial: AlbumContentsUiState,
        controller: AppController? = null,
    ) {
        state = initial
        composeRule.setContent {
            GalleryTheme {
                AlbumContentsScreen(
                    state = state,
                    callbacks = AlbumContentsCallbacks(
                        onFocus = { uri -> state = state.copy(focusUri = uri) },
                        onActivate = { activated += it },
                        onCall = { called += it },
                        onActions = { actions += it },
                        onBack = { backCalls++ },
                        onLoadMore = { loadMoreCalls++ },
                        onSearch = { searchCalls++ },
                    ),
                    controller = controller,
                    onRetry = { },
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun theHeaderShowsTheBucketNameAndCountAndThereIsNoTabStrip() {
        setScreen(contentsState(items).copy(total = 120))

        composeRule.onNodeWithText("Camera").assertIsDisplayed()
        composeRule.onNodeWithText("120 items", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tab-strip").assertDoesNotExist()
        composeRule.onNodeWithTag("album-grid").assertIsFocused()
    }

    @Test
    fun okOpensTheViewerSequenceAndCallPlaysVideo() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        setScreen(contentsState(listOf(clip)))

        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertEquals(listOf(clip), activated) }

        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.Call) }
        composeRule.runOnIdle { assertEquals(listOf(clip), called) }
    }

    @Test
    fun starOpensTheSingleItemActions() {
        setScreen(contentsState(items, focusIndex = 2))

        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.Multiply) }
        composeRule.runOnIdle { assertEquals(listOf(items[2]), actions) }

        composeRule.onNodeWithTag("hint-*").performClick()
        composeRule.runOnIdle { assertEquals(listOf(items[2], items[2]), actions) }
    }

    @Test
    fun theGridWrapsInBothDirections() {
        setScreen(contentsState(items))

        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.DirectionUp) }
        composeRule.runOnIdle { assertEquals(items[3].uri, state.focusUri) }

        state = contentsState(items, focusIndex = items.lastIndex)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.runOnIdle { assertEquals(items.first().uri, state.focusUri) }
    }

    @Test
    fun hintsAreHonestAndOfferSearchButNeverTabs() {
        setScreen(contentsState(items))

        composeRule.onNodeWithTag("hint-Call").assertExists()
        composeRule.onNodeWithTag("hint-*").assertExists()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-▲").assertDoesNotExist()
    }

    @Test
    fun backReturnsToAlbums() {
        setScreen(contentsState(items))

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(1, backCalls) }
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }

    @Test
    fun hardwareStarCallAndPoundActOnTheAlbumGrid() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        val controller = AppController(Navigator())
        setScreen(contentsState(listOf(clip)), controller = controller)

        composeRule.runOnIdle {
            assertTrue(controller.handleKey(HardwareKey.Star))
            assertEquals(listOf(clip), actions)
            assertTrue(controller.handleKey(HardwareKey.Pound))
            assertEquals(1, searchCalls)
            assertTrue(controller.handleKey(HardwareKey.Call))
        }
        assertEquals(listOf(clip), called)
    }

    @Test
    fun favoriteStarsRenderOnTheAlbumTiles() {
        setScreen(contentsState(items))

        composeRule.onAllNodesWithTag("favorite-badge", useUnmergedTree = true).assertCountEquals(items.size)
        composeRule.onNodeWithContentDescription(items.first().name).assertIsDisplayed()
    }

    @Test
    fun clearingTheGridHandsFocusToTheEmptyState() {
        setScreen(contentsState(items))
        composeRule.onNodeWithTag("album-grid").assertIsFocused()

        state = AlbumContentsUiState(loading = false, columns = 3, title = "Camera")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("album-empty").assertIsFocused()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }

    @Test
    fun anEmptyAlbumShowsAMessageAndKeepsOpenAndActionsHonest() {
        setScreen(
            AlbumContentsUiState(
                loading = false,
                columns = 3,
                title = "Camera",
            ),
        )

        composeRule.onNodeWithTag("album-empty").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-Call").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-*").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-Back").assertDoesNotExist()
    }

    @Test
    fun loadingPlaceholdersAreTheFocusTarget() {
        setScreen(AlbumContentsUiState(loading = true, columns = 3, title = "Camera"))

        composeRule.onNodeWithTag("album-grid-loading").assertIsFocused()
        composeRule.onAllNodesWithTag("favorite-badge", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun poundOpensSearchFromTheAlbumGridAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(contentsState(items), controller = controller)

        composeRule.onNodeWithTag("album-grid").performKeyInput { pressKey(Key.Pound) }
        composeRule.runOnIdle { assertEquals(1, searchCalls) }

        composeRule.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        composeRule.onNodeWithTag("hint-#").assertExists()
        composeRule.onNodeWithTag("hint-#").performClick()
        assertEquals(3, searchCalls)
        composeRule.onNodeWithTag("hint-Call").assertExists()
    }
}
