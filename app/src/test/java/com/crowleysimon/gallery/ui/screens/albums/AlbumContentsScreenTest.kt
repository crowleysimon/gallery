package com.crowleysimon.gallery.ui.screens.albums

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.domain.GalleryGroup
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.photos.AlbumContentsScreenRobot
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
    val composeRule = ComponentActivityHarness()
    private val screen = AlbumContentsScreenRobot(composeRule)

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
        screen.setContent {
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
        screen.waitForIdle()
    }

    @Test
    fun theHeaderShowsTheBucketNameAndCountAndThereIsNoTabStrip() {
        setScreen(contentsState(items).copy(total = 120))

        screen.assertAlbumTitleDisplayed("Camera")
        screen.assertItemCountDisplayed(120)
        screen.assertTabsAbsent()
        screen.assertGridFocused()
    }

    @Test
    fun okOpensTheViewerSequenceAndCallPlaysVideo() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        setScreen(contentsState(listOf(clip)))

        screen.pressGridKey(Key.DirectionCenter)
        screen.runOnIdle { assertEquals(listOf(clip), activated) }

        screen.pressGridKey(Key.Call)
        screen.runOnIdle { assertEquals(listOf(clip), called) }
    }

    @Test
    fun starOpensTheSingleItemActions() {
        setScreen(contentsState(items, focusIndex = 2))

        screen.pressGridKey(Key.Multiply)
        screen.runOnIdle { assertEquals(listOf(items[2]), actions) }

        screen.clickHint("*")
        screen.runOnIdle { assertEquals(listOf(items[2], items[2]), actions) }
    }

    @Test
    fun theGridWrapsInBothDirections() {
        setScreen(contentsState(items))

        screen.pressGridKey(Key.DirectionUp)
        screen.runOnIdle { assertEquals(items[3].uri, state.focusUri) }

        state = contentsState(items, focusIndex = items.lastIndex)
        screen.waitForIdle()
        screen.pressGridKey(Key.DirectionDown)
        screen.runOnIdle { assertEquals(items.first().uri, state.focusUri) }
    }

    @Test
    fun hintsAreHonestAndOfferSearchButNeverTabs() {
        setScreen(contentsState(items))

        screen.assertHintExists("Call")
        screen.assertHintExists("*")
        screen.assertHintExists("#")
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Back")
        screen.assertHintAbsent("▲")
    }

    @Test
    fun backReturnsToAlbums() {
        setScreen(contentsState(items))

        screen.pressBack()
        screen.runOnIdle { assertEquals(1, backCalls) }
        screen.assertHintAbsent("Back")
    }

    @Test
    fun hardwareStarCallAndPoundActOnTheAlbumGrid() {
        val clip = galleryItem(0, name = "clip.mp4", type = MediaType.VIDEO, durationMs = 65_000)
        val controller = AppController(Navigator())
        setScreen(contentsState(listOf(clip)), controller = controller)

        screen.runOnIdle {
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

        screen.assertFavoriteBadgeCount(items.size)
        screen.assertPhotoDisplayed(items.first().name)
    }

    @Test
    fun clearingTheGridHandsFocusToTheEmptyState() {
        setScreen(contentsState(items))
        screen.assertGridFocused()

        state = AlbumContentsUiState(loading = false, columns = 3, title = "Camera")
        screen.waitForIdle()

        screen.assertEmptyStateFocused()
        screen.assertHintExists("#")
        screen.assertHintAbsent("Back")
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

        screen.assertEmptyStateDisplayed()
        screen.assertHintAbsent("OK")
        screen.assertHintAbsent("Call")
        screen.assertHintAbsent("*")
        screen.assertHintExists("#")
        screen.assertHintAbsent("Back")
    }

    @Test
    fun loadingPlaceholdersAreTheFocusTarget() {
        setScreen(AlbumContentsUiState(loading = true, columns = 3, title = "Camera"))

        screen.assertLoadingGridFocused()
        screen.assertFavoriteBadgeCount(0)
    }

    @Test
    fun poundOpensSearchFromTheAlbumGridAndTheHintIsTappable() {
        val controller = AppController(Navigator())
        setScreen(contentsState(items), controller = controller)

        screen.pressGridKey(Key.Pound)
        screen.runOnIdle { assertEquals(1, searchCalls) }

        screen.runOnIdle { assertTrue(controller.handleKey(HardwareKey.Pound)) }
        assertEquals(2, searchCalls)

        screen.assertHintExists("#")
        screen.clickHint("#")
        assertEquals(3, searchCalls)
        screen.assertHintExists("Call")
    }
}
