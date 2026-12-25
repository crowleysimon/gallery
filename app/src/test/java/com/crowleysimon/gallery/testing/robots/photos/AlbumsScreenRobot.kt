package com.crowleysimon.gallery.testing.robots.photos

import androidx.compose.ui.input.key.Key
import com.crowleysimon.gallery.testing.robots.ComponentActivityHarness
import com.crowleysimon.gallery.testing.robots.ScreenRobot

/** Compose interactions specific to the album list and its numbered menu. */
class AlbumsScreenRobot(
    driver: ComponentActivityHarness,
) : ScreenRobot<ComponentActivityHarness>(driver) {
    fun assertAlbumsHeaderDisplayed() = assertFirstTextDisplayed("Albums")

    fun assertAlbumCountDisplayed(count: Int) = assertTextDisplayed("$count albums", substring = true)

    fun assertAlbumRowDisplayed(title: String, count: Int) {
        assertTextDisplayed(title)
        assertTextDisplayed("$count items")
        driver.assertDescriptionDisplayed(title)
    }

    fun assertListFocused() = assertTagFocused(ALBUMS_LIST)

    fun pressListKey(key: Key) = keyInput(listOf(key), ALBUMS_LIST)

    fun assertTabsFocused() = assertTagFocused(TAB_STRIP)

    fun pressTabsKey(key: Key) = keyInput(listOf(key), TAB_STRIP)

    fun assertPartialBannerDisplayed() = assertTagDisplayed(PARTIAL_BANNER)

    fun assertPartialBannerFocused() = assertTagFocused(PARTIAL_BANNER)

    fun pressPartialBannerKey(key: Key) = keyInput(listOf(key), PARTIAL_BANNER)

    fun clickPartialBanner() = clickTag(PARTIAL_BANNER)

    fun pressNumberedMenuKey(key: Key) = keyInput(listOf(key), NUMBERED_MENU)

    fun assertHintBarAbsent() = assertTagAbsent(HINT_BAR)

    fun pressBack() {
        driver.runOnUiThread { driver.activity.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    fun assertEmptyStateFocused() = assertTagFocused(ALBUMS_EMPTY)

    fun assertEmptyStateDisplayed() = assertTagDisplayed(ALBUMS_EMPTY)

    fun pressEmptyStateKey(key: Key) = keyInput(listOf(key), ALBUMS_EMPTY)

    fun assertHintExists(hint: String) = assertTagExists("hint-$hint")

    fun assertHintAbsent(hint: String) = assertTagAbsent("hint-$hint")

    fun clickHint(hint: String) = clickTag("hint-$hint")

    private companion object {
        const val ALBUMS_LIST = "albums-list"
        const val ALBUMS_EMPTY = "albums-empty"
        const val TAB_STRIP = "tab-strip"
        const val PARTIAL_BANNER = "partial-banner"
        const val NUMBERED_MENU = "numbered-menu"
        const val HINT_BAR = "hint-bar"
    }
}
