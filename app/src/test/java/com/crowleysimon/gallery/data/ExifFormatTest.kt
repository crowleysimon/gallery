package com.crowleysimon.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExifFormatTest {
    @Test
    fun apertureUsesTheFSlashForm() {
        assertEquals("f/1.8", ExifFormat.fNumber(1.8))
        assertEquals("f/2.0", ExifFormat.fNumber(2.0))
        assertNull(ExifFormat.fNumber(null))
        assertNull(ExifFormat.fNumber(0.0))
    }

    @Test
    fun exposureUsesAFractionBelowASecondAndSecondsAboveIt() {
        assertEquals("1/125 s", ExifFormat.exposure(0.008))
        assertEquals("1/3 s", ExifFormat.exposure(0.3))
        assertEquals("2 s", ExifFormat.exposure(2.0))
        assertEquals("1.5 s", ExifFormat.exposure(1.5))
        assertNull(ExifFormat.exposure(null))
        assertNull(ExifFormat.exposure(0.0))
    }

    @Test
    fun focalLengthKeepsOneDecimalAndTheMillimetreUnit() {
        assertEquals("4.2 mm", ExifFormat.focalLength(4.2))
        assertEquals("50.0 mm", ExifFormat.focalLength(50.0))
        assertNull(ExifFormat.focalLength(null))
        assertNull(ExifFormat.focalLength(-1.0))
    }

    @Test
    fun isoNeedsAPositiveValue() {
        assertEquals("100", ExifFormat.iso(100))
        assertNull(ExifFormat.iso(-1))
        assertNull(ExifFormat.iso(0))
    }
}
