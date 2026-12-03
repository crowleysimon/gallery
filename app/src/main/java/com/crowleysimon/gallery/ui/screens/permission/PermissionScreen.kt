package com.crowleysimon.gallery.ui.screens.permission

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.isInitialPress

/**
 * Onboarding for [AccessState.NotRequested] and recovery for
 * [AccessState.Denied]. The root only routes those two states here; partial
 * and full access show the shell instead.
 */
@Composable
fun PermissionScreen(
    state: AccessState,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val action = when (state) {
        AccessState.NotRequested -> onRequest
        AccessState.Denied -> onOpenSettings
        AccessState.Partial, AccessState.Full -> null
    }
    BackHandler { onExit() }
    LaunchedEffect(state) { focusRequester.requestFocus() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("permission-screen")
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Call, Key.DirectionCenter, Key.Enter -> {
                        if (isInitialPress(event.nativeKeyEvent.repeatCount)) action?.invoke()
                        true
                    }

                    else -> false
                }
            },
    ) {
        ScreenHeader(title = stringResource(R.string.title_permission))
        Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp)) {
            when (state) {
                AccessState.NotRequested -> {
                    Text(
                        text = stringResource(R.string.permission_not_requested_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.permission_not_requested_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AccessState.Denied -> {
                    Text(
                        text = stringResource(R.string.permission_denied_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.permission_denied_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AccessState.Partial, AccessState.Full -> Unit
            }
        }
        HintBar(
            hints = when (state) {
                AccessState.NotRequested -> listOf(
                    Hint(
                        key = "OK",
                        label = stringResource(R.string.permission_grant),
                        onClick = onRequest,
                    ),
                    Hint(
                        key = "Call",
                        label = stringResource(R.string.permission_grant),
                        onClick = onRequest,
                    ),
                )

                AccessState.Denied -> listOf(
                    Hint(
                        key = "OK",
                        label = stringResource(R.string.permission_open_settings),
                        onClick = onOpenSettings,
                    ),
                    Hint(
                        key = "Call",
                        label = stringResource(R.string.permission_open_settings),
                        onClick = onOpenSettings,
                    ),
                )

                AccessState.Partial, AccessState.Full -> emptyList()
            },
        )
    }
}
