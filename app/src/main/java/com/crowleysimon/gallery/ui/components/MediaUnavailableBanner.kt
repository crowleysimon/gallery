package com.crowleysimon.gallery.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.crowleysimon.gallery.R

@Composable
fun MediaUnavailableBanner(visible: Boolean = true, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (!visible) return
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("media-unavailable"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = androidx.compose.ui.res.stringResource(R.string.media_unavailable),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) {
            Text(androidx.compose.ui.res.stringResource(R.string.hint_retry))
        }
    }
}
