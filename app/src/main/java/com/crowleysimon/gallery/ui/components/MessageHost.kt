package com.crowleysimon.gallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crowleysimon.gallery.data.MessageStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.LaunchedEffect

/**
 * Transient app-level message above the screen's hint bar. Messages are string
 * resources; the most recent one wins and disappears after a short beat.
 */
@Composable
fun MessageHost(
    store: MessageStore,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var message by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(store) {
        store.messages.collectLatest { id ->
            message = id
            delay(MESSAGE_MILLIS)
            if (message == id) message = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        content()
        message?.let { id ->
            Text(
                text = stringResource(id),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 72.dp)
                    .wrapContentWidth()
                    .background(
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("message-host"),
            )
        }
    }
}

private const val MESSAGE_MILLIS = 2_500L
