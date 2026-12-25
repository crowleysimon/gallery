package com.crowleysimon.gallery.ui.screens.details

import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.testing.robots.favorites.FavoriteDetailRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DetailsScreenTest {
    @get:Rule
    val details = FavoriteDetailRobot()

    private var closeCalls = 0

    private fun setScreen(rows: List<DetailRow> = listOf(
        DetailRow(R.string.details_label_name, "Beach.jpg"),
        DetailRow(R.string.details_label_size, "2.4 MB"),
    )) {
        details.show(
            rows = rows,
            onClose = { closeCalls++ },
        )
    }

    @Test
    fun rowsAreReadOnlyAndThereIsNoOkAction() {
        setScreen()

        details.assertScreenFocused()
        details.assertDetailDisplayed("Name")
        details.assertTextOccurrences("Beach.jpg", expected = 2)
        details.assertDetailDisplayed("2.4 MB")
        details.assertNoOkAction()
    }

    @Test
    fun downScrollsLongContentAndUpScrollsBack() {
        val rows = (0 until 30).map { DetailRow(R.string.details_label_name, "Value-$it") }
        setScreen(rows)
        details.assertDetailNotDisplayed("Value-29")

        details.scrollDown(25)
        details.waitForIdle()
        details.assertDetailDisplayed("Value-29")

        details.scrollUp(25)
        details.waitForIdle()
        details.assertDetailDisplayed("Value-0")
    }

    @Test
    fun backClosesTheScreen() {
        setScreen()

        details.back()

        assertEquals(1, closeCalls)
    }
}
