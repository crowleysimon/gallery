package com.crowleysimon.gallery.ui.screens.search

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchBackActionTest {
    @Test
    fun aVisibleImeIsClosedBeforeAnythingElse() {
        assertEquals(
            SearchBackAction.HideIme,
            searchBackAction(imeVisible = true, resultsFocused = true, fieldFocused = false),
        )
        assertEquals(
            SearchBackAction.HideIme,
            searchBackAction(imeVisible = true, resultsFocused = false, fieldFocused = true),
        )
    }

    @Test
    fun resultsReturnToTheFieldWhenTheImeIsHidden() {
        assertEquals(
            SearchBackAction.FocusField,
            searchBackAction(imeVisible = false, resultsFocused = true, fieldFocused = false),
        )
    }

    @Test
    fun aFocusedFieldClosesOnceTheImeIsHidden() {
        assertEquals(
            SearchBackAction.Close,
            searchBackAction(imeVisible = false, resultsFocused = false, fieldFocused = true),
        )
        assertEquals(
            SearchBackAction.Close,
            searchBackAction(imeVisible = false, resultsFocused = false, fieldFocused = false),
        )
    }
}
