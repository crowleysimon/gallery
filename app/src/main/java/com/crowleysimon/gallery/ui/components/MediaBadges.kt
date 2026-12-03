package com.crowleysimon.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.crowleysimon.family.ui.icons.FamilyIcons
import com.crowleysimon.gallery.domain.Formatters

/** Video length and favorite star in the bottom-right corner of a grid tile. */
@Composable
fun MediaBadges(durationMs: Long, favorite: Boolean, modifier: Modifier = Modifier) {
    if (durationMs <= 0 && !favorite) return

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (durationMs > 0) {
            Text(
                text = Formatters.duration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
        if (favorite) {
            Icon(
                imageVector = FamilyIcons.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier
                    .size(12.dp)
                    .testTag("favorite-badge"),
            )
        }
    }
}
