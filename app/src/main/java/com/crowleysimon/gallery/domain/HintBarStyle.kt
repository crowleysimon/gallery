package com.crowleysimon.gallery.domain

enum class HintBarStyle {
    FULL,
    COMPACT,
    OFF;

    fun next(): HintBarStyle = when (this) {
        FULL -> COMPACT
        COMPACT -> OFF
        OFF -> FULL
    }

    fun previous(): HintBarStyle = when (this) {
        FULL -> OFF
        OFF -> COMPACT
        COMPACT -> FULL
    }
}
