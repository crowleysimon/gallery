package com.crowleysimon.gallery.ui.screens.details

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.MutedText
import com.crowleysimon.family.ui.components.ScreenHeader
import kotlinx.coroutines.launch

@Composable
fun DetailsRoute(
    uri: String,
    onClose: () -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    LaunchedEffect(uri) { viewModel.start(uri) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    DetailsScreen(state = state, onClose = onClose, onRetry = viewModel::retry)
}

/**
 * Read-only facts. No row is interactive and there is deliberately no OK
 * action; Up/Down scroll the weighted content column.
 */
@Composable
fun DetailsScreen(
    state: DetailsUiState,
    onClose: () -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    BackHandler(onBack = onClose)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("details-screen")
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        scope.launch { scroll.scrollBy(-SCROLL_STEP) }
                        true
                    }

                    Key.DirectionDown -> {
                        scope.launch { scroll.scrollBy(SCROLL_STEP) }
                        true
                    }

                    else -> false
                }
            },
    ) {
        ScreenHeader(
            title = stringResource(R.string.title_details),
            subtitle = state.title.takeIf { !state.loading && it.isNotBlank() },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .testTag("details-loading"),
                    )
                }

                state.unavailable -> {
                    MediaUnavailableBanner(
                        onRetry = onRetry,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    )
                }

                state.rows.isEmpty() -> {
                    MutedText(
                        text = stringResource(R.string.details_unavailable),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        state.rows.forEachIndexed { index, row ->
                            if (index > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail-row")
                                    .padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(row.label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = row.value,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
        HintBar(hints = emptyList())
    }
}

private const val SCROLL_STEP = 120f
