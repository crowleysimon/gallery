package com.crowleysimon.gallery.ui.components

import com.crowleysimon.family.ui.input.isInitialPress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crowleysimon.gallery.R

/**
 * The focusable partial-access banner shared by every root. OK selects more,
 * Up reaches the tab strip and Down returns to the content below.
 */
@Composable
fun PartialAccessBanner(
    focused: Boolean,
    focusRequester: FocusRequester,
    onFocused: (Boolean) -> Unit,
    onSelectMore: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Text(
        text = stringResource(R.string.root_partial_banner),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, shape)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = shape,
            )
            .testTag("partial-banner")
            .focusRequester(focusRequester)
            .onFocusChanged { onFocused(it.isFocused) }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) onSelectMore()
                        true
                    }

                    Key.DirectionUp -> {
                        onUp()
                        true
                    }

                    Key.DirectionDown -> {
                        onDown()
                        true
                    }

                    else -> false
                }
            }
            .clickable(onClick = onSelectMore)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
