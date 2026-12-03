package com.crowleysimon.gallery.domain

import java.text.NumberFormat
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formatters {
    private val byteUnits = arrayOf("B", "KB", "MB", "GB", "TB", "PB")

    fun size(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0)
        if (safe < 1024) return "$safe B"
        var amount = safe.toDouble()
        var unit = 0
        while (amount >= 1024 && unit < byteUnits.lastIndex) {
            amount /= 1024.0
            unit++
        }
        val number = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            maximumFractionDigits = 1
            minimumFractionDigits = 0
        }
        return "${number.format(amount)} ${byteUnits[unit]}"
    }

    fun duration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0)) / 1000
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.US, minutes, seconds)
        }
    }

    fun date(epochSec: Long, clock: Clock): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
            .withZone(clock.zone)
            .format(Instant.ofEpochSecond(epochSec))

    fun dateTime(epochSec: Long, clock: Clock): String =
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault())
            .withZone(clock.zone)
            .format(Instant.ofEpochSecond(epochSec))
}
