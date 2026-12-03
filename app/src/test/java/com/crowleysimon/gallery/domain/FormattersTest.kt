package com.crowleysimon.gallery.domain

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FormattersTest {
    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)
    private val originalLocale = Locale.getDefault()

    @Before
    fun setLocale() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun sizesUseBinaryUnitsWithOneDecimal() {
        assertEquals("512 B", Formatters.size(512))
        assertEquals("1.5 KB", Formatters.size(1536))
        assertEquals("2 MB", Formatters.size(2L * 1024 * 1024))
    }

    @Test
    fun durationsAreMinutesAndSeconds() {
        assertEquals("0:00", Formatters.duration(0))
        assertEquals("1:23", Formatters.duration(83_400))
        assertEquals("1:02:03", Formatters.duration(3_723_000))
    }

    @Test
    fun datesUseTheInjectedClockZone() {
        val instant = Instant.parse("2026-10-20T12:00:00Z").epochSecond
        assertEquals("20 Oct 2026", Formatters.date(instant, clock))
        assertEquals("20 Oct 2026, 12:00", Formatters.dateTime(instant, clock))
    }
}
