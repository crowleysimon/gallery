package com.crowleysimon.gallery.ui.nav

import androidx.compose.runtime.saveable.SaverScope
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.testing.galleryItem
import com.crowleysimon.gallery.ui.openActionsDetails
import com.crowleysimon.gallery.ui.openActionsSlideshow
import com.crowleysimon.gallery.ui.openSearchDetails
import com.crowleysimon.gallery.ui.openSettings
import com.crowleysimon.gallery.ui.openSortFilter
import com.crowleysimon.gallery.ui.openViewerDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatorTest {
    @Test
    fun pushPopReplaceAndPopToRootKeepTheInvariant() {
        val navigator = Navigator()
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
        navigator.push(Screen.Settings)
        navigator.push(Screen.SortFilter)
        assertEquals(Screen.SortFilter, navigator.current)
        navigator.replaceTop(Screen.Details("content://media/1"))
        assertEquals(Screen.Details("content://media/1"), navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Settings, navigator.current)
        navigator.push(Screen.Search)
        navigator.popToRoot()
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun everyScreenSaveKeyRoundTrips() {
        val screens = listOf(
            Screen.Root(RootTab.PHOTOS),
            Screen.Root(RootTab.ALBUMS),
            Screen.Root(RootTab.FAVORITES),
            Screen.Album("bucket/one two"),
            Screen.Album("bucket/three", "Holidays"),
            Screen.Viewer(
                "content://media/external/images/media/1",
                ViewerSource("photos"),
            ),
            Screen.Viewer(
                "content://media/external/video/media/2",
                ViewerSource("photos"),
                autoplayVideo = true,
            ),
            Screen.Viewer(
                "content://media/external/images/media/3",
                ViewerSource.favorites(),
                startSlideshow = true,
            ),
            Screen.Search,
            Screen.Details("content://media/external/video/media/2"),
            Screen.Actions(ActionsSource(listOf("content://media/external/images/media/1"))),
            Screen.SortFilter,
            Screen.Settings,
            Screen.Permission,
        )
        screens.forEach { screen ->
            assertEquals(screen, screenForKey(screen.saveKey()))
        }
    }

    @Test
    fun navigatorSaverRebuildsOnlyKnownScreens() {
        val navigator = Navigator()
        navigator.push(Screen.Search)
        navigator.push(Screen.Details("content://media/1"))

        val keys = with(NavigatorSaver) {
            SaverScope { true }.save(navigator)
        }
        assertTrue(keys is List<*>)

        @Suppress("UNCHECKED_CAST")
        val restored = NavigatorSaver.restore(keys as List<String>)
        assertEquals(Screen.Details("content://media/1"), restored?.current)
        assertEquals(
            listOf(Screen.Root(RootTab.PHOTOS), Screen.Search, Screen.Details("content://media/1")),
            restored?.saveKeys()?.mapNotNull(::screenForKey),
        )
    }

    @Test
    fun restoredStackGetsARootWhenTheSavedBaseIsNotARoot() {
        val restored = NavigatorSaver.restore(listOf("search", "settings"))

        assertEquals(
            listOf(Screen.Root(RootTab.PHOTOS), Screen.Search, Screen.Settings),
            restored?.saveKeys()?.mapNotNull(::screenForKey),
        )
    }

    @Test
    fun restoredStackKeepsItsOwnRootTab() {
        val restored = NavigatorSaver.restore(listOf("root:albums", "search"))

        assertEquals(
            listOf(Screen.Root(RootTab.ALBUMS), Screen.Search),
            restored?.saveKeys()?.mapNotNull(::screenForKey),
        )
    }

    @Test
    fun legacyAlbumKeysDecodeWithoutAName() {
        assertEquals(Screen.Album("legacy"), screenForKey("album:bGVnYWN5"))
    }

    @Test
    fun viewerLaunchModesRoundTripSeparately() {
        val uri = "content://media/external/images/media/7"
        val slideshow = Screen.Viewer(uri, ViewerSource.photos(), startSlideshow = true)
        val autoplay = Screen.Viewer(uri, ViewerSource.photos(), autoplayVideo = true)

        assertEquals(slideshow, screenForKey(slideshow.saveKey()))
        assertEquals(autoplay, screenForKey(autoplay.saveKey()))
        assertEquals(
            Screen.Viewer("foo", ViewerSource("bar"), startSlideshow = true),
            screenForKey("viewer:Zm9v:YmFy:slideshow"),
        )
    }

    @Test
    fun staleSavedKeysAreDropped() {
        assertNull(screenForKey("not-a-screen"))
        assertNull(screenForKey("album:"))
        assertNull(screenForKey("viewer:content://media/1"))
        assertNull(screenForKey("viewer:Zm9v:YmFy:not-play"))
        assertNull(screenForKey("viewer:Zm9v:YmFy:cGxheTp0b28"))
        // A token may not repeat, and only one launch mode may be set.
        assertNull(screenForKey("viewer:Zm9v:YmFy:cGxheQ:cGxheQ"))
        assertNull(screenForKey("viewer:Zm9v:YmFy:slideshow:slideshow"))
        assertNull(screenForKey("viewer:Zm9v:YmFy:play:slideshow"))
        assertNull(screenForKey("actions:"))
        assertNull(screenForKey("actions:not-base64"))
    }

    @Test
    fun actionsSourceRoundTripsOneAndManyUrisIncludingPunctuation() {
        val uris = listOf(
            "content://media/external/images/media/1",
            "content://media/external/images/media/2?name=a,b c#frag",
        )
        val source = ActionsSource(uris)

        assertEquals(source, ActionsSource.decode(source.encode()))
        assertEquals(
            Screen.Actions(source),
            screenForKey(Screen.Actions(source).saveKey()),
        )
        assertEquals(
            Screen.Actions(ActionsSource(listOf(uris.first()))),
            screenForKey(Screen.Actions(ActionsSource(listOf(uris.first()))).saveKey()),
        )
    }

    @Test
    fun actionsSourceRoundTripsTheAllowSelectFlag() {
        val uris = listOf("content://media/external/images/media/1")
        val source = ActionsSource(uris, allowSelect = false)

        assertEquals(source, ActionsSource.decode(source.encode()))
        assertEquals(Screen.Actions(source), screenForKey(Screen.Actions(source).saveKey()))
        assertEquals(
            ActionsSource(uris, allowSelect = true),
            ActionsSource.decode(ActionsSource(uris).encode()),
        )
    }

    @Test
    fun savedActionsWithoutTheFlagStillAllowSelect() {
        val legacy = "Y29udGVudDovL21lZGlhL2V4dGVybmFsL2ltYWdlcy9tZWRpYS8x"

        assertEquals(
            ActionsSource(listOf("content://media/external/images/media/1")),
            ActionsSource.decode(legacy),
        )
        assertEquals(
            ViewerSource.photos(),
            ActionsSource.decode(legacy)?.viewerSource,
        )
    }

    @Test
    fun actionsSourceRoundTripsTheViewerSource() {
        val uri = "content://media/external/images/media/1"
        val sources = listOf(
            ViewerSource.photos(),
            ViewerSource.favorites(),
            ViewerSource.album("bucket/one two"),
            ViewerSource.search("9to5 holiday"),
        )

        sources.forEach { viewerSource ->
            val source = ActionsSource(
                uris = listOf(uri),
                allowSelect = false,
                viewerSource = viewerSource,
            )
            val decoded = ActionsSource.decode(source.encode())
            assertEquals(source, decoded)
            assertEquals(viewerSource, decoded?.viewerSource)
            assertEquals(
                Screen.Actions(source),
                screenForKey(Screen.Actions(source).saveKey()),
            )
        }
    }

    @Test
    fun emptyActionsSourceRoundTripsAndCanHideSortFilter() {
        val source = ActionsSource(
            uris = emptyList(),
            allowSelect = false,
            viewerSource = ViewerSource.favorites(),
            allowSortFilter = false,
        )

        assertEquals(source, ActionsSource.decode(source.encode()))
        assertEquals(
            Screen.Actions(source),
            screenForKey(Screen.Actions(source).saveKey()),
        )
        assertEquals(
            ActionsSource(emptyList()),
            ActionsSource.decode(ActionsSource(emptyList()).encode()),
        )
    }

    @Test
    fun staleActionsSourceMarkersAreRejected() {
        assertNull(ActionsSource.decode("~!not-base64!Y29udGVudDovL21lZGlhLzE"))
        assertNull(ActionsSource.decode("!cGhvdG9z!"))
    }

    @Test
    fun openingDetailsFromActionsReplacesTheMenu() {
        val navigator = Navigator()
        navigator.push(Screen.Actions(ActionsSource(listOf("content://media/1"))))

        openActionsDetails(navigator, "content://media/1")

        assertEquals(Screen.Details("content://media/1"), navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun actionsSlideshowReplacesTheMenuAndKeepsTheViewerSource() {
        val navigator = Navigator()
        val actions = Screen.Actions(
            ActionsSource(
                uris = listOf("content://media/1"),
                viewerSource = ViewerSource.favorites(),
            ),
        )
        navigator.push(actions)

        openActionsSlideshow(navigator, actions, "content://media/1")

        assertEquals(
            Screen.Viewer(
                "content://media/1",
                ViewerSource.favorites(),
                startSlideshow = true,
            ),
            navigator.current,
        )
        assertTrue(navigator.pop())
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun actionsSortAndSettingsReplaceTheMenuAndReturnToTheGrid() {
        val navigator = Navigator()
        navigator.push(Screen.Actions(ActionsSource(listOf("content://media/1"))))

        openSortFilter(navigator)
        assertEquals(Screen.SortFilter, navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)

        navigator.push(Screen.Actions(ActionsSource(listOf("content://media/1"))))
        openSettings(navigator)
        assertEquals(Screen.Settings, navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Root(RootTab.PHOTOS), navigator.current)
    }

    @Test
    fun openingDetailsFromTheViewerKeepsTheCurrentItemBeneathIt() {
        val navigator = Navigator()
        val viewer = Screen.Viewer(
            uri = "content://media/1",
            source = ViewerSource.photos(),
            autoplayVideo = true,
        )
        navigator.push(viewer)

        openViewerDetails(navigator, viewer, "content://media/2")

        assertEquals(Screen.Details("content://media/2"), navigator.current)
        assertTrue(navigator.pop())
        assertEquals(
            Screen.Viewer("content://media/2", ViewerSource.photos(), autoplayVideo = false),
            navigator.current,
        )
    }

    @Test
    fun openingDetailsFromASlideshowViewerResetsTheLaunchMode() {
        val navigator = Navigator()
        val viewer = Screen.Viewer(
            uri = "content://media/1",
            source = ViewerSource.photos(),
            startSlideshow = true,
        )
        navigator.push(viewer)

        openViewerDetails(navigator, viewer, "content://media/2")

        assertEquals(Screen.Details("content://media/2"), navigator.current)
        assertTrue(navigator.pop())
        assertFalse((navigator.current as Screen.Viewer).startSlideshow)
    }

    @Test
    fun openingDetailsFromSearchKeepsTheSearchBeneathIt() {
        val navigator = Navigator()
        navigator.push(Screen.Search)

        openSearchDetails(navigator, galleryItem(0))

        assertEquals(Screen.Details(galleryItem(0).uri), navigator.current)
        assertTrue(navigator.pop())
        assertEquals(Screen.Search, navigator.current)
    }

    @Test
    fun removedRoutesAreReportedForSaveableStateEviction() {
        val removed = mutableListOf<Screen>()
        val navigator = Navigator()
        navigator.onScreenRemoved = { removed += it }

        navigator.push(Screen.Search)
        navigator.push(Screen.Details("content://media/1"))
        navigator.replaceTop(Screen.Settings)
        navigator.push(Screen.SortFilter)
        navigator.pop()
        navigator.popToRoot()

        assertEquals(
            listOf(
                Screen.Details("content://media/1"),
                Screen.SortFilter,
                Screen.Settings,
                Screen.Search,
            ),
            removed,
        )
    }

    @Test
    fun keyOverridesAreOwnerKeyed() {
        val controller = AppController(Navigator())
        var ownerA = 0
        var ownerB = 0
        val a = Any()
        val b = Any()
        controller.setKeyOverride(a) { ownerA++; true }
        controller.handleKey(HardwareKey.Call)
        controller.setKeyOverride(b) { ownerB++; true }
        controller.handleKey(HardwareKey.Call)
        controller.clearKeyOverride(a)
        controller.handleKey(HardwareKey.Call)
        assertEquals(1, ownerA)
        assertEquals(2, ownerB)
    }

    @Test
    fun disabledShortcutsDoNothing() {
        val controller = AppController(Navigator())
        var fired = 0
        controller.setKeyOverride(Any()) { fired++; true }
        controller.hardwareShortcutsEnabled = false
        controller.handleKey(HardwareKey.Call)
        assertEquals(0, fired)
    }
}
