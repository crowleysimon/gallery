package com.crowleysimon.gallery.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/** Where a freshly composed root should put focus. */
enum class RootEntryFocus { Content, Tabs }

/**
 * A tab switch is driven by the strip, so the new root hands focus back to its
 * strip instead of dropping the user into the grid. Only a cold entry (or a
 * root reached some other way) starts in the content.
 */
val LocalRootEntryFocus = staticCompositionLocalOf { RootEntryFocus.Content }
