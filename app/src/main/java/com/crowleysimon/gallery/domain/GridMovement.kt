package com.crowleysimon.gallery.domain

/** Pure D-pad movement over a row-major grid with wrapped edges. */
object GridMovement {
    private const val KEY_UP = 19
    private const val KEY_DOWN = 20
    private const val KEY_LEFT = 21
    private const val KEY_RIGHT = 22

    fun move(index: Int, count: Int, columns: Int, keyCode: Int): Int {
        if (count <= 0) return 0
        val cols = columns.coerceAtLeast(1)
        val current = index.coerceIn(0, count - 1)
        val row = current / cols
        val column = current % cols
        val rowStart = row * cols
        val rowEnd = (rowStart + cols - 1).coerceAtMost(count - 1)

        return when (keyCode) {
            KEY_LEFT -> if (current > rowStart) current - 1 else rowEnd
            KEY_RIGHT -> if (current < rowEnd) current + 1 else rowStart
            KEY_UP -> if (row == 0) {
                val lastRowStart = ((count - 1) / cols) * cols
                val lastRowEnd = count - 1
                lastRowStart + column.coerceAtMost(lastRowEnd - lastRowStart)
            } else {
                current - cols
            }
            KEY_DOWN -> {
                val nextRowStart = rowStart + cols
                if (nextRowStart < count) {
                    val nextRowEnd = (nextRowStart + cols - 1).coerceAtMost(count - 1)
                    nextRowStart + column.coerceAtMost(nextRowEnd - nextRowStart)
                } else {
                    0
                }
            }
            else -> current
        }
    }
}
