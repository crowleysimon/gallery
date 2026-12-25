package com.crowleysimon.gallery.ui.components

import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import com.crowleysimon.gallery.testing.robots.hintbar.HintBarRobot
import com.crowleysimon.gallery.testing.robots.hintbar.HintBarStyleRobot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HintBarTest {
    @get:Rule
    val harness = ScreenTestHarness()

    private val hints = HintBarRobot(harness)

    @Test
    fun hintsRenderAndTapsRunTheirAction() {
        var tapped = 0
        hints.render(onOpen = { tapped++ }, onSearch = { tapped += 10 })
        hints.assertLabelsDisplayed()
        hints.clickOpen()
        hints.clickSearch()
        assertEquals(11, tapped)
    }

    @Test
    fun hintBarAndCellsCannotTakeFocusWhileCellsStayTappable() {
        var tapped = 0
        hints.render(onOpen = { tapped++ }, onSearch = { tapped += 10 })

        hints.assertCannotFocusBar()
        hints.assertCellsStayClickableWithoutTakingFocus()
        hints.clickOkCell()
        assertEquals(1, tapped)
    }

    @Test
    fun theProvidedStyleDrivesEveryBarAndLoadsAfterTheFirstValue() {
        val style = HintBarStyleRobot(harness)
        style.render()

        style.assertBarAbsent()
        style.setFull()
        style.assertBarExists()
        style.setOff()
        style.assertBarAbsent()
        style.setCompact()
        style.assertBarExists()
    }
}
