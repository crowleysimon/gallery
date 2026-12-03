package com.crowleysimon.gallery.ui.screens.viewer

/**
 * The on-screen geometry of a fitted, possibly rotated photo.
 *
 * [visibleWidth]/[visibleHeight] are the dimensions the user actually sees at
 * 1× after [layerScale] has been applied. Pan and edge rules must use these
 * numbers, not the raw MediaStore width/height: EXIF rotation can change the
 * aspect ratio, and a 90° or 270° turn swaps the fitted dimensions.
 */
internal data class ViewerFit(
    val visibleWidth: Float,
    val visibleHeight: Float,
    val layerScale: Float,
)

internal object ViewerGeometry {
    fun fit(
        imageWidth: Float,
        imageHeight: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        quarterTurns: Int,
    ): ViewerFit {
        if (
            imageWidth <= 0f ||
            imageHeight <= 0f ||
            viewportWidth <= 0f ||
            viewportHeight <= 0f
        ) {
            return ViewerFit(viewportWidth, viewportHeight, 1f)
        }

        // Unrotated ContentScale.Fit into the viewport.
        val aspect = imageWidth / imageHeight
        val fitWidth: Float
        val fitHeight: Float
        if (viewportWidth / viewportHeight > aspect) {
            fitHeight = viewportHeight
            fitWidth = viewportHeight * aspect
        } else {
            fitWidth = viewportWidth
            fitHeight = viewportWidth / aspect
        }

        // The layer is rotated as a whole, so odd turns swap the fitted box.
        val oddTurn = quarterTurns % 2 != 0
        val rotatedWidth = if (oddTurn) fitHeight else fitWidth
        val rotatedHeight = if (oddTurn) fitWidth else fitHeight

        // The rotated box can exceed the viewport (e.g. 3:4 portrait turned
        // sideways). Scaling the whole layer keeps every edge visible.
        val layerScale = minOf(
            1f,
            viewportWidth / rotatedWidth,
            viewportHeight / rotatedHeight,
        )
        return ViewerFit(
            visibleWidth = rotatedWidth * layerScale,
            visibleHeight = rotatedHeight * layerScale,
            layerScale = layerScale,
        )
    }
}
