package com.crowleysimon.gallery.testing.robots.photos

import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import org.junit.Assert.assertEquals

/** Compose interactions specific to the photo library screen. */
class PhotosScreenRobot(driver: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(driver) {
    fun assertPhotoDisplayed(name: String) = driver.assertDescriptionDisplayed(name)

    fun clickPhoto(name: String) = clickDescription(name)

    fun assertLibraryCountDisplayed(count: Int) = assertTextDisplayed("$count items", substring = true)

    fun assertDateGroupDisplayed(label: String) = assertTextDisplayed(label)

    fun assertGridFocused() = assertTagFocused(PHOTO_GRID)

    fun assertGridDisplayed() = assertTagDisplayed(PHOTO_GRID)

    fun assertGridAbsent() = assertTagAbsent(PHOTO_GRID)

    fun pressGridKey(key: Key) = keyInput(listOf(key), PHOTO_GRID)

    fun assertLoadingGridFocused() = assertTagFocused(PHOTO_GRID_LOADING)

    fun pressLoadingGridKey(key: Key) = keyInput(listOf(key), PHOTO_GRID_LOADING)

    fun assertTabsFocused() = assertTagFocused(TAB_STRIP)

    fun pressTabsKey(key: Key) = keyInput(listOf(key), TAB_STRIP)

    fun assertPartialBannerFocused() = assertTagFocused(PARTIAL_BANNER)

    fun pressPartialBannerKey(key: Key) = keyInput(listOf(key), PARTIAL_BANNER)

    fun clickPartialBanner() = clickTag(PARTIAL_BANNER)

    fun assertEmptyStateDisplayed() = assertTagDisplayed(PHOTOS_EMPTY)

    fun assertEmptyStateAbsent() = assertTagAbsent(PHOTOS_EMPTY)

    fun pressEmptyStateKey(key: Key) = keyInput(listOf(key), PHOTOS_EMPTY)

    fun assertPlaceholderCount(expected: Int) = assertEquals(expected, tagCount(PLACEHOLDER_TILE))

    fun assertFavoriteBadgeCount(expected: Int) {
        assertEquals(expected, tagCount(FAVORITE_BADGE, useUnmergedTree = true))
    }

    fun assertHintExists(hint: String) = assertTagExists("hint-$hint")

    fun assertHintAbsent(hint: String) = assertTagAbsent("hint-$hint")

    fun clickHint(hint: String) = clickTag("hint-$hint")

    private companion object {
        const val PHOTO_GRID = "photo-grid"
        const val PHOTO_GRID_LOADING = "photo-grid-loading"
        const val TAB_STRIP = "tab-strip"
        const val PARTIAL_BANNER = "partial-banner"
        const val PHOTOS_EMPTY = "photos-empty"
        const val PLACEHOLDER_TILE = "placeholder-tile"
        const val FAVORITE_BADGE = "favorite-badge"
    }
}
