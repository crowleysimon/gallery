package com.crowleysimon.gallery.testing.robots.photos

import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import org.junit.Assert.assertEquals

/** Compose interactions specific to the contents of one album. */
class AlbumContentsScreenRobot(
    driver: ComponentActivityHarness,
) : ScreenRobot<ComponentActivityHarness>(driver) {
    fun assertAlbumTitleDisplayed(title: String) = assertTextDisplayed(title)

    fun assertItemCountDisplayed(count: Int) = assertTextDisplayed("$count items", substring = true)

    fun pressBack() {
        driver.runOnUiThread { driver.activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun assertTabsAbsent() = assertTagAbsent(TAB_STRIP)

    fun assertGridFocused() = assertTagFocused(ALBUM_GRID)

    fun pressGridKey(key: Key) = keyInput(listOf(key), ALBUM_GRID)

    fun assertLoadingGridFocused() = assertTagFocused(ALBUM_GRID_LOADING)

    fun assertEmptyStateFocused() = assertTagFocused(ALBUM_EMPTY)

    fun assertEmptyStateDisplayed() = assertTagDisplayed(ALBUM_EMPTY)

    fun assertPhotoDisplayed(name: String) = driver.assertDescriptionDisplayed(name)

    fun assertFavoriteBadgeCount(expected: Int) {
        assertEquals(expected, tagCount(FAVORITE_BADGE, useUnmergedTree = true))
    }

    fun assertHintExists(hint: String) = assertTagExists("hint-$hint")

    fun assertHintAbsent(hint: String) = assertTagAbsent("hint-$hint")

    fun clickHint(hint: String) = clickTag("hint-$hint")

    private companion object {
        const val ALBUM_GRID = "album-grid"
        const val ALBUM_GRID_LOADING = "album-grid-loading"
        const val ALBUM_EMPTY = "album-empty"
        const val TAB_STRIP = "tab-strip"
        const val FAVORITE_BADGE = "favorite-badge"
    }
}
