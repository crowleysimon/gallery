package com.crowleysimon.gallery.domain

/** Pure D-pad movement over a row-major grid with wrapped edges. */
object GridMovement {
    private const val KEY_UP = 19
    private const val KEY_DOWN = 20
    private const val KEY_LEFT = 21
    private const val KEY_RIGHT = 22

    fun move(index: Int, count: Int, columns: Int, keyCode: Int): Int {
        if (count <= 0) return 0
        return move(index = index, groupSizes = listOf(count), columns = columns, keyCode = keyCode)
    }

    fun move(index: Int, groupSizes: List<Int>, columns: Int, keyCode: Int): Int {
        val cols = columns.coerceAtLeast(1)
        val rows = visualRows(groupSizes, cols)
        if (rows.isEmpty()) return 0

        val total = rows.last().last + 1
        val current = index.coerceIn(0, total - 1)
        val rowIndex = rows.indexOfFirst { current in it }
        val row = rows[rowIndex]
        val column = current - row.first

        return when (keyCode) {
            KEY_LEFT -> if (current > row.first) current - 1 else row.last
            KEY_RIGHT -> if (current < row.last) current + 1 else row.first
            KEY_UP -> {
                val targetRow = if (rowIndex == 0) rows.last() else rows[rowIndex - 1]
                targetRow.first + column.coerceAtMost(targetRow.last - targetRow.first)
            }
            KEY_DOWN -> {
                if (rowIndex < rows.lastIndex) {
                    val targetRow = rows[rowIndex + 1]
                    targetRow.first + column.coerceAtMost(targetRow.last - targetRow.first)
                } else {
                    0
                }
            }
            else -> current
        }
    }

    fun isFirstRow(index: Int, groupSizes: List<Int>, columns: Int): Boolean {
        val cols = columns.coerceAtLeast(1)
        val firstGroupSize = groupSizes.firstOrNull { it > 0 } ?: return false
        val total = groupSizes.sumOf { it.coerceAtLeast(0) }
        val current = index.coerceIn(0, total - 1)
        return current < firstGroupSize.coerceAtMost(cols)
    }

    private fun visualRows(groupSizes: List<Int>, columns: Int): List<IntRange> {
        val rows = mutableListOf<IntRange>()
        var start = 0
        for (size in groupSizes) {
            if (size <= 0) continue
            var remaining = size
            while (remaining > 0) {
                val rowLength = remaining.coerceAtMost(columns)
                rows += start until (start + rowLength)
                start += rowLength
                remaining -= rowLength
            }
        }
        return rows
    }
}
