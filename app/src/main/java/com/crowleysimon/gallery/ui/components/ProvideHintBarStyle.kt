package com.crowleysimon.gallery.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.components.LocalFamilyHintBarStyle
import com.crowleysimon.gallery.domain.HintBarStyle

fun HintBarStyle.toFamily(): FamilyHintBarStyle = when (this) {
    HintBarStyle.FULL -> FamilyHintBarStyle.DEFAULT
    HintBarStyle.COMPACT -> FamilyHintBarStyle.COMPACT
    HintBarStyle.OFF -> FamilyHintBarStyle.OFF
}

/**
 * Wires the stored style into every bar in [content]. A null style means the
 * DataStore has not produced its first value yet, so the root keeps the bar
 * space reserved without flashing the default.
 */
@Composable
fun ProvideHintBarStyle(
    style: HintBarStyle?,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFamilyHintBarStyle provides (style?.toFamily() ?: FamilyHintBarStyle.OFF),
        content = content,
    )
}
