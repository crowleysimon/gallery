package com.crowleysimon.gallery.ui.screens.actions

import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.testing.robots.actions.ActionsRobot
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
    val actions = ActionsRobot()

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
        actions.showScreen(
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

    @Test
    fun aSinglePhotoOffersAllEightNumberedActions() {
        setScreen()

        actions.assertMenuFocused()
        actions.assertActionsDisplayed("1 Slideshow")
        actions.assertActionsDisplayed("2 Favorite")
        actions.assertActionsDisplayed("3 Share")
        actions.assertActionsDisplayed("4 Delete")
        actions.assertActionsDisplayed("5 Details")
        actions.assertActionsDisplayed("6 Select")
        actions.assertActionsDisplayed("7 Sort & filter")
        actions.assertActionsDisplayed("8 Settings")
        actions.assertNoHintBar()
    }

    @Test
    fun aFavoriteItemFlipsTheSecondLabel() {
        setScreen(isFavorite = true)

        actions.assertActionsDisplayed("2 Unfavorite")
        actions.assertActionsDisplayed("1 Slideshow")
    }

    @Test
    fun numberShortcutsAndOkRunTheAction() {
        setScreen()

        actions.pressShortcut(2)
        actions.runOnIdle { assertEquals(1, toggleCalls) }

        // Re-composition keeps the second row selected; OK repeats the action.
        actions.confirmSelectedAction()
        actions.runOnIdle { assertEquals(2, toggleCalls) }

        actions.pressShortcut(3)
        actions.runOnIdle { assertEquals(listOf(listOf(item.uri)), shares) }

        actions.pressShortcut(4)
        actions.runOnIdle { assertEquals(listOf(listOf(item.uri)), deletes) }

        actions.pressShortcut(5)
        actions.runOnIdle { assertEquals(listOf(item.uri), details) }

        actions.pressShortcut(6)
        actions.runOnIdle { assertEquals(listOf(item.uri), selects) }

        actions.pressShortcut(7)
        actions.runOnIdle { assertEquals(1, sortFilterCalls) }

        actions.pressShortcut(8)
        actions.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun slideshowRunsForASinglePhotoAndIsNumberedFirst() {
        setScreen()

        actions.pressShortcut(1)

        actions.runOnIdle { assertEquals(listOf(item.uri), slideshows) }
    }

    @Test
    fun aVideoOmitsSlideshowAndKeepsTheNumberedOrder() {
        val video = galleryItem(1, name = "Clip.mp4", type = MediaType.VIDEO)
        setScreen(items = listOf(video))

        actions.assertActionsDisplayed("1 Favorite")
        actions.assertActionsDisplayed("2 Share")
        actions.assertActionsDisplayed("6 Sort & filter")
        actions.assertActionsDisplayed("7 Settings")
        actions.assertActionsAbsent("Slideshow")
    }

    @Test
    fun albumAndFavoritesSourcesOmitSelect() {
        setScreen(allowSelect = false)

        actions.assertActionsDisplayed("1 Slideshow")
        actions.assertActionsDisplayed("5 Details")
        actions.assertActionsDisplayed("6 Sort & filter")
        actions.assertActionsDisplayed("7 Settings")
        actions.assertActionsAbsent("Select")
        actions.assertActionsAbsent("8")
    }

    @Test
    fun multipleItemsOfferShareDeleteAndTheGlobalSettingsEntries() {
        val other = galleryItem(1)
        setScreen(items = listOf(item, other))

        actions.assertActionsDisplayed("1 Share")
        actions.assertActionsDisplayed("2 Delete")
        actions.assertActionsDisplayed("3 Sort & filter")
        actions.assertActionsDisplayed("4 Settings")
        actions.assertActionsAbsent("Slideshow")
        actions.assertActionsAbsent("Details")
        actions.assertActionsAbsent("Select")

        actions.pressShortcut(1)
        actions.runOnIdle {
            assertEquals(listOf(listOf(item.uri, other.uri)), shares)
        }
    }

    @Test
    fun aVanishedItemShowsAnHonestMessageAlongsideTheGlobalRoutes() {
        setScreen(items = emptyList(), requestedCount = 1)

        actions.assertActionsDisplayed("This item is no longer available")
        // The dead item rows are gone, but Settings stays reachable so the
        // menu is not a trap.
        actions.assertActionsDisplayed("1 Sort & filter")
        actions.assertActionsDisplayed("2 Settings")
        actions.assertActionsAbsent("Share")
        actions.assertActionsAbsent("Delete")
        actions.assertActionsAbsent("Details")
        actions.assertActionsAbsent("Favorite")
        actions.assertNoHintBar()
    }

    @Test
    fun anEmptyLibraryMenuOffersSortFilterAndSettingsOnly() {
        setScreen(items = emptyList())

        actions.assertActionsDisplayed("1 Sort & filter")
        actions.assertActionsDisplayed("2 Settings")
        actions.assertActionsAbsent("Share")
        actions.assertActionsAbsent("Delete")
        actions.assertActionsAbsent("Details")
        actions.assertActionsAbsent("Favorite")
        actions.assertActionsAbsent("Slideshow")
        actions.assertNoHintBar()

        actions.pressShortcut(1)
        actions.runOnIdle { assertEquals(1, sortFilterCalls) }
        actions.pressShortcut(2)
        actions.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun favoritesHideTheDeadSortAndFilterRow() {
        setScreen(allowSortFilter = false)

        actions.assertActionsAbsent("Sort & filter")
        actions.assertActionsDisplayed("7 Settings")
    }

    @Test
    fun anEmptyFavoritesMenuStillReachesSettings() {
        setScreen(items = emptyList(), allowSortFilter = false)

        actions.assertActionsDisplayed("1 Settings")
        actions.assertActionsAbsent("Sort & filter")
        actions.pressShortcut(1)
        actions.runOnIdle { assertEquals(1, settingsCalls) }
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        actions.back()
        assertEquals(1, closeCalls)
        assertTrue(details.isEmpty())
        actions.assertNoHintBar()
    }
}
