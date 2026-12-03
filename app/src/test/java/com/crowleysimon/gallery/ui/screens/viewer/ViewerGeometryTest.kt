package com.crowleysimon.gallery.ui.screens.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerGeometryTest {
    private val epsilon = 0.01f
    private val viewportWidth = 480f
    private val viewportHeight = 640f

    @Test
    fun portraitFitsAtEveryQuarterTurn() {
        val expected = mapOf(
            0 to ViewerFit(480f, 640f, 1f),
            1 to ViewerFit(480f, 360f, 0.75f),
            2 to ViewerFit(480f, 640f, 1f),
            3 to ViewerFit(480f, 360f, 0.75f),
        )

        expected.forEach { (turns, fit) ->
            val actual = ViewerGeometry.fit(300f, 400f, viewportWidth, viewportHeight, turns)
            assertEquals("width at $turns", fit.visibleWidth, actual.visibleWidth, epsilon)
            assertEquals("height at $turns", fit.visibleHeight, actual.visibleHeight, epsilon)
            assertEquals("layer scale at $turns", fit.layerScale, actual.layerScale, epsilon)
        }
    }

    @Test
    fun landscapeFitsAtEveryQuarterTurn() {
        val expected = mapOf(
            0 to ViewerFit(480f, 270f, 1f),
            1 to ViewerFit(270f, 480f, 1f),
            2 to ViewerFit(480f, 270f, 1f),
            3 to ViewerFit(270f, 480f, 1f),
        )

        expected.forEach { (turns, fit) ->
            val actual = ViewerGeometry.fit(640f, 360f, viewportWidth, viewportHeight, turns)
            assertEquals("width at $turns", fit.visibleWidth, actual.visibleWidth, epsilon)
            assertEquals("height at $turns", fit.visibleHeight, actual.visibleHeight, epsilon)
            assertEquals("layer scale at $turns", fit.layerScale, actual.layerScale, epsilon)
        }
    }

    @Test
    fun rotatedVisibleSizeNeverExceedsTheViewport() {
        val images = listOf(300f to 400f, 640f to 360f, 400f to 300f, 360f to 640f)
        images.forEach { (width, height) ->
            for (turns in 0..3) {
                val fit = ViewerGeometry.fit(width, height, viewportWidth, viewportHeight, turns)
                assertTrue(
                    "$width x $height at $turns is too wide: ${fit.visibleWidth}",
                    fit.visibleWidth <= viewportWidth + epsilon,
                )
                assertTrue(
                    "$width x $height at $turns is too tall: ${fit.visibleHeight}",
                    fit.visibleHeight <= viewportHeight + epsilon,
                )
            }
        }
    }

    @Test
    fun unknownImageDimensionsFallBackToTheViewport() {
        val fit = ViewerGeometry.fit(0f, 0f, viewportWidth, viewportHeight, 1)

        assertEquals(viewportWidth, fit.visibleWidth, epsilon)
        assertEquals(viewportHeight, fit.visibleHeight, epsilon)
        assertEquals(1f, fit.layerScale, epsilon)
    }
}
