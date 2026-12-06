package com.crowleysimon.gallery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.ui.components.LocalRootEntryFocus
import com.crowleysimon.gallery.ui.components.RootEntryFocus
import com.crowleysimon.gallery.ui.nav.ActionsSource
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.screens.actions.ActionsRoute
import com.crowleysimon.gallery.ui.screens.albums.AlbumContentsRoute
import com.crowleysimon.gallery.ui.screens.details.DetailsRoute
import com.crowleysimon.gallery.ui.screens.permission.PermissionScreen
import com.crowleysimon.gallery.ui.screens.search.SearchRoute
import com.crowleysimon.gallery.ui.screens.settings.SettingsRoute
import com.crowleysimon.gallery.ui.screens.sortfilter.SortFilterRoute
import com.crowleysimon.gallery.ui.screens.viewer.ViewerRoute
import com.crowleysimon.gallery.viewerForGridCall

/**
 * The app's root: an honest access gate in front of the root tabs.
 *
 * Each tab is a full-screen root supplied by the activity ([photosContent],
 * [albumsContent], [favoritesContent]) and is wrapped in a saveable-state
 * provider keyed by [Screen.saveKey], so a tab's scroll position and remembered
 * content survive switching away and back.
 */
@Composable
fun GalleryRoot(
    navigator: Navigator,
    controller: AppController,
    access: AccessState,
    permissionAsked: Boolean,
    onRequestAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    onShare: (List<String>) -> Unit,
    onDelete: (List<String>) -> Unit,
    photosContent: @Composable () -> Unit,
    albumsContent: @Composable () -> Unit,
    favoritesContent: @Composable () -> Unit,
) {
    // AccessChecker already encodes this distinction; keep the root honest if
    // a caller ever hands over a stale "denied" before the first request.
    val effectiveAccess = if (access == AccessState.Denied && !permissionAsked) {
        AccessState.NotRequested
    } else {
        access
    }

    val bypassAccessGate =
        (navigator.current as? Screen.Viewer)?.source?.isExternal == true ||
            (navigator.previous as? Screen.Viewer)?.source?.isExternal == true

    if (!bypassAccessGate &&
        (effectiveAccess == AccessState.NotRequested || effectiveAccess == AccessState.Denied)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                ),
        ) {
            PermissionScreen(
                state = effectiveAccess,
                onRequest = onRequestAccess,
                onOpenSettings = onOpenSettings,
                onExit = onExit,
            )
        }
    } else {
        val screen = navigator.current
        // Owned outside the route branch: a pushed viewer unmounts the root,
        // and this holder is what restores its scroll/focus state on return.
        val stateHolder = rememberSaveableStateHolder()
        // Evict a popped screen's saveable state so a later route with the
        // same key (or a re-used search) starts clean. Root tabs keep their
        // state across replaceTop: switching away and back is not a pop.
        DisposableEffect(navigator, stateHolder) {
            val previous = navigator.onScreenRemoved
            navigator.onScreenRemoved = { removed ->
                evictScreenState(stateHolder, removed)
                previous?.invoke(removed)
            }
            onDispose { navigator.onScreenRemoved = previous }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (screen is Screen.Viewer) {
                        Modifier
                    } else {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                            ),
                        )
                    },
                ),
        ) {
            when (screen) {
                is Screen.Viewer -> ViewerRoute(
                    screen = screen,
                    controller = controller,
                    onClose = {
                        if (!navigator.pop()) onExit()
                    },
                    onShare = onShare,
                    onDelete = onDelete,
                    onDetails = { uri -> openViewerDetails(navigator, screen, uri) },
                    onSearch = { uri -> openViewerSearch(navigator, screen, uri) },
                )

                    is Screen.Details -> DetailsRoute(
                        uri = screen.uri,
                        onClose = { navigator.pop() },
                    )

                    is Screen.SortFilter -> SortFilterRoute(
                        onClose = { navigator.pop() },
                    )

                    is Screen.Settings -> SettingsRoute(
                        onRequestAccess = onRequestAccess,
                        onOpenSettings = onOpenSettings,
                        onClose = { navigator.pop() },
                    )

                    is Screen.Search -> SearchRoute(
                        onClose = { navigator.pop() },
                        onOpen = { item, query ->
                            navigator.push(
                                Screen.Viewer(
                                    uri = item.uri,
                                    source = ViewerSource.search(query),
                                ),
                            )
                        },
                        onDetails = { item -> openSearchDetails(navigator, item) },
                        controller = controller,
                    )

                    is Screen.Actions -> ActionsRoute(
                        source = screen.source,
                        onShare = onShare,
                        onDelete = onDelete,
                        onDetails = { uri -> openActionsDetails(navigator, uri) },
                        onSlideshow = { uri -> openActionsSlideshow(navigator, screen, uri) },
                        onSortFilter = { openSortFilter(navigator) },
                        onSettings = { openSettings(navigator) },
                        onClose = { navigator.pop() },
                    )

                    is Screen.Album -> stateHolder.SaveableStateProvider(screen.saveKey()) {
                        AlbumContentsRoute(
                            bucketId = screen.bucketId,
                            bucketName = screen.bucketName,
                            onBack = { navigator.pop() },
                            onOpenViewer = { item ->
                                navigator.push(
                                    Screen.Viewer(
                                        uri = item.uri,
                                        source = ViewerSource.album(screen.bucketId),
                                    ),
                                )
                            },
                            onCall = { item ->
                                navigator.push(
                                    viewerForGridCall(
                                        item,
                                        ViewerSource.album(screen.bucketId),
                                    ),
                                )
                            },
                            onActions = { item ->
                                navigator.push(
                                    Screen.Actions(
                                        ActionsSource(
                                            uris = listOf(item.uri),
                                            allowSelect = false,
                                            viewerSource = ViewerSource.album(screen.bucketId),
                                        ),
                                    ),
                                )
                            },
                            onSearch = { navigator.push(Screen.Search) },
                            controller = controller,
                        )
                    }

                    else -> {
                        val selected = (screen as? Screen.Root)?.tab ?: RootTab.PHOTOS
                        var previousTab by remember { mutableStateOf<RootTab?>(null) }
                        // A tab switch always comes from the strip (key or tap), so the new
                        // root should hand focus back to the strip. A cold entry starts in
                        // the content, and the flag is cleared once the transition settles.
                        val entryFocus = if (previousTab != null && previousTab != selected) {
                            RootEntryFocus.Tabs
                        } else {
                            RootEntryFocus.Content
                        }
                        SideEffect { previousTab = selected }

                        CompositionLocalProvider(LocalRootEntryFocus provides entryFocus) {
                            stateHolder.SaveableStateProvider(Screen.Root(selected).saveKey()) {
                                when (selected) {
                                    RootTab.PHOTOS -> photosContent()
                                    RootTab.ALBUMS -> albumsContent()
                                    RootTab.FAVORITES -> favoritesContent()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

/**
 * The empty-library Actions route: global Sort & filter/Settings entries with
 * no media actions. Favorites hides Sort & filter because its order is fixed.
 */
internal fun emptyActionsScreen(
    viewerSource: ViewerSource,
    allowSortFilter: Boolean = true,
): Screen.Actions = Screen.Actions(
    ActionsSource(
        uris = emptyList(),
        allowSelect = false,
        viewerSource = viewerSource,
        allowSortFilter = allowSortFilter,
    ),
)

/**
 * Popped non-root screens must not keep their saved navigation state. Root
 * tabs are replaced (not popped) on a tab switch and must keep theirs.
 */
internal fun evictScreenState(stateHolder: SaveableStateHolder, screen: Screen) {
    if (screen !is Screen.Root) stateHolder.removeState(screen.saveKey())
}

/** Actions Details replaces the menu, so Back lands on the grid, not the menu. */
internal fun openActionsDetails(navigator: Navigator, uri: String) {
    navigator.replaceTop(Screen.Details(uri))
}

/**
 * Slideshow replaces the menu with the viewer built from the menu's source, so
 * Back returns to the grid the menu was opened from.
 */
internal fun openActionsSlideshow(
    navigator: Navigator,
    actions: Screen.Actions,
    uri: String,
) {
    navigator.replaceTop(
        Screen.Viewer(
            uri = uri,
            source = actions.source.viewerSource,
            startSlideshow = true,
        ),
    )
}

internal fun openSearchDetails(navigator: Navigator, item: MediaItem) {
    navigator.push(Screen.Details(item.uri))
}

internal fun openSortFilter(navigator: Navigator) {
    navigator.replaceTop(Screen.SortFilter)
}

internal fun openSettings(navigator: Navigator) {
    navigator.replaceTop(Screen.Settings)
}

/**
 * Details from the viewer keeps the current item underneath. The replacement
 * forces a paused reload (the viewer route's player is disposed while Details
 * is on top), which is the honest state to return to.
 */
internal fun openViewerDetails(navigator: Navigator, viewer: Screen.Viewer, uri: String) {
    navigator.replaceTop(
        Screen.Viewer(
            uri = uri,
            source = viewer.source,
            autoplayVideo = false,
            startSlideshow = false,
        ),
    )
    navigator.push(Screen.Details(uri))
}

/**
 * Search from the viewer keeps the current item underneath, exactly like
 * Details: Back from Search lands on the photo being viewed, not the one the
 * route originally opened, and playback resumes paused.
 */
internal fun openViewerSearch(navigator: Navigator, viewer: Screen.Viewer, uri: String) {
    navigator.replaceTop(
        Screen.Viewer(
            uri = uri,
            source = viewer.source,
            autoplayVideo = false,
            startSlideshow = false,
        ),
    )
    navigator.push(Screen.Search)
}
