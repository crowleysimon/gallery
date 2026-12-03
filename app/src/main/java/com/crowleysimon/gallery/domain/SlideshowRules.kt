package com.crowleysimon.gallery.domain

object SlideshowRules {
    fun intervalMillis(seconds: Int): Long = seconds.coerceAtLeast(1) * 1000L

    fun nextIndex(current: Int, count: Int): Int? {
        if (count <= 0) return null
        val next = current + 1
        return if (next in 0 until count) next else null
    }
}
