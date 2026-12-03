package com.crowleysimon.gallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomRulesTest {
    @Test
    fun zoomInGoesFromFitToTwoTimesOnlyOnce() {
        assertEquals(ZoomState(1f, 0f, 0f), ZoomRules.fit())
        val zoomed = ZoomRules.zoomIn(ZoomRules.fit())
        assertEquals(2f, zoomed.scale)
        assertEquals(zoomed, ZoomRules.zoomIn(zoomed))
    }

    @Test
    fun panClampsToTheImageEdges() {
        val zoomed = ZoomRules.zoomIn(ZoomRules.fit())
        val topLeft = ZoomRules.pan(zoomed, -10_000f, -10_000f, 100f, 100f, 200f, 200f)
        assertEquals(-150f, topLeft.offsetX)
        assertEquals(-150f, topLeft.offsetY)

        val bottomRight = ZoomRules.pan(zoomed, 10_000f, 10_000f, 100f, 100f, 200f, 200f)
        assertEquals(150f, bottomRight.offsetX)
        assertEquals(150f, bottomRight.offsetY)

        val clamped = ZoomRules.pan(bottomRight, 50f, 50f, 100f, 100f, 200f, 200f)
        assertEquals(150f, clamped.offsetX)
        assertEquals(150f, clamped.offsetY)
    }

    @Test
    fun edgeTestsReportWhenPanningHasReachedASide() {
        val atLeft = ZoomState(2f, -150f, 0f)
        val atRight = ZoomState(2f, 150f, 0f)
        assertTrue(ZoomRules.atLeftEdge(atLeft, 100f, 200f))
        assertFalse(ZoomRules.atRightEdge(atLeft, 100f, 200f))
        assertTrue(ZoomRules.atRightEdge(atRight, 100f, 200f))
        assertFalse(ZoomRules.atLeftEdge(atRight, 100f, 200f))
        assertTrue(ZoomRules.atLeftEdge(ZoomRules.fit(), 100f, 200f))
        assertTrue(ZoomRules.atRightEdge(ZoomRules.fit(), 100f, 200f))
    }
}
