package com.crowleysimon.gallery.domain

sealed interface DateGroupLabel {
    data object Today : DateGroupLabel
    data object Yesterday : DateGroupLabel
    data class Month(val month: java.time.Month) : DateGroupLabel
    data class MonthYear(val month: java.time.Month, val year: Int) : DateGroupLabel
}
