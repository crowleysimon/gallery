package com.crowleysimon.gallery.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.crowleysimon.family.ui.theme.FamilyAccent
import com.crowleysimon.family.ui.theme.FamilyTheme

val GalleryAccent = FamilyAccent(
    lightPrimary = Color(0xFFBF2C6B),
    lightOnPrimary = Color(0xFFFFFFFF),
    lightPrimaryContainer = Color(0xFFFDDCEB),
    lightOnPrimaryContainer = Color(0xFF52092B),
    darkPrimary = Color(0xFFFF9EC4),
    darkOnPrimary = Color(0xFF3B061E),
    darkPrimaryContainer = Color(0xFF591836),
    darkOnPrimaryContainer = Color(0xFFFFD4E5),
)

@Composable
fun GalleryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    FamilyTheme(
        accent = GalleryAccent,
        darkTheme = darkTheme,
        colorSchemeOverride = { base ->
            if (darkTheme) {
                base.copy(
                    tertiary = Color(0xFFF2B23C),
                    onTertiary = Color(0xFF3F2E00),
                    tertiaryContainer = Color(0xFF5C4600),
                    onTertiaryContainer = Color(0xFFFFE3A8),
                )
            } else {
                base.copy(
                    tertiary = Color(0xFF7A5400),
                    onTertiary = Color(0xFFFFFFFF),
                    tertiaryContainer = Color(0xFFFFDF9E),
                    onTertiaryContainer = Color(0xFF2C2000),
                )
            }
        },
        content = content,
    )
}
