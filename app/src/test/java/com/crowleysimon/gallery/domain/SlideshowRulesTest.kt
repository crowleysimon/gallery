package com.crowleysimon.gallery.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlideshowRulesTest {
    @Test
    fun intervalSecondsBecomeMillis() {
        assertEquals(5_000L, SlideshowRules.intervalMillis(5))
    }

    @Test
    fun nextIndexAdvancesUntilTheLastItem() {
        assertEquals(1, SlideshowRules.nextIndex(0, 3))
        assertEquals(2, SlideshowRules.nextIndex(1, 3))
        assertNull(SlideshowRules.nextIndex(2, 3))
        assertNull(SlideshowRules.nextIndex(0, 0))
    }
}
