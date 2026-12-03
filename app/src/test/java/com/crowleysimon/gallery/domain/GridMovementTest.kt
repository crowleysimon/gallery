package com.crowleysimon.gallery.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class GridMovementTest {
    @Test
    fun movesWithinRowsAndWrapsAtRowEdges() {
        assertEquals(1, GridMovement.move(0, 10, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(0, GridMovement.move(2, 10, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(9, GridMovement.move(9, 10, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(9, GridMovement.move(9, 10, 3, KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(2, GridMovement.move(0, 10, 3, KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test
    fun movesBetweenRowsAndWrapsAtTheEdges() {
        assertEquals(3, GridMovement.move(0, 10, 3, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(6, GridMovement.move(3, 10, 3, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(9, GridMovement.move(6, 10, 3, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(0, GridMovement.move(9, 10, 3, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(9, GridMovement.move(0, 10, 3, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(6, GridMovement.move(9, 10, 3, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(5, GridMovement.move(8, 10, 3, KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun thePartialLastRowUsesItsRealEnd() {
        assertEquals(8, GridMovement.move(7, 10, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(6, GridMovement.move(8, 10, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(9, GridMovement.move(8, 10, 3, KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun emptyGridAndUnknownKeysReturnZeroOrTheSameIndex() {
        assertEquals(0, GridMovement.move(0, 0, 3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(4, GridMovement.move(4, 10, 3, KeyEvent.KEYCODE_ENTER))
    }
}
