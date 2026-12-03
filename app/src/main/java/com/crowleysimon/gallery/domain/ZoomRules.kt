package com.crowleysimon.gallery.domain

import kotlin.math.max

data class ZoomState(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
)

object ZoomRules {
    fun fit(): ZoomState = ZoomState(scale = 1f, offsetX = 0f, offsetY = 0f)

    fun zoomIn(current: ZoomState): ZoomState =
        if (current.scale <= 1f) current.copy(scale = 2f) else current

    fun pan(
        state: ZoomState,
        dx: Float,
        dy: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): ZoomState {
        if (state.scale <= 1f) return fit()
        val maxX = max(0f, (imageWidth * state.scale - viewportWidth) / 2f)
        val maxY = max(0f, (imageHeight * state.scale - viewportHeight) / 2f)
        return state.copy(
            offsetX = (state.offsetX + dx).coerceIn(-maxX, maxX),
            offsetY = (state.offsetY + dy).coerceIn(-maxY, maxY),
        )
    }

    fun atLeftEdge(state: ZoomState, viewportWidth: Float, imageWidth: Float): Boolean {
        if (state.scale <= 1f) return true
        val maxX = max(0f, (imageWidth * state.scale - viewportWidth) / 2f)
        return maxX == 0f || state.offsetX <= -maxX + 0.01f
    }

    fun atRightEdge(state: ZoomState, viewportWidth: Float, imageWidth: Float): Boolean {
        if (state.scale <= 1f) return true
        val maxX = max(0f, (imageWidth * state.scale - viewportWidth) / 2f)
        return maxX == 0f || state.offsetX >= maxX - 0.01f
    }
}
