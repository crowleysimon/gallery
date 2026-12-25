package com.crowleysimon.gallery.testing.robots.favorites

import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesRoute
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesViewModel
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import org.junit.rules.TestRule

/** Owns the real Favorites route and its exact provider-page scroll trigger. */
class FavoritesPagingRobot(
    private val harness: ComponentActivityHarness = ComponentActivityHarness(),
) : ScreenRobot<ComponentActivityHarness>(harness), TestRule by harness {
    fun showRoute(
        onActivate: (MediaItem) -> Unit,
        onCall: (MediaItem) -> Unit,
        onTabSelected: (RootTab) -> Unit,
        onSelectMore: () -> Unit,
        onExit: () -> Unit,
        onActions: (MediaItem) -> Unit,
        viewModel: FavoritesViewModel,
    ) {
        setContent {
            GalleryTheme {
                FavoritesRoute(
                    onActivate = onActivate,
                    onCall = onCall,
                    onTabSelected = onTabSelected,
                    onSelectMore = onSelectMore,
                    onExit = onExit,
                    onActions = onActions,
                    viewModel = viewModel,
                )
            }
        }
    }

    fun scrollToNextPageBoundary() {
        scrollToIndex(FAVORITES_GRID, NEXT_PAGE_TRIGGER_INDEX)
    }
}

private const val FAVORITES_GRID = "favorites-grid"
private const val NEXT_PAGE_TRIGGER_INDEX = 195
