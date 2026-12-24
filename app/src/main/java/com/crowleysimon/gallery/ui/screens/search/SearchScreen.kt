package com.crowleysimon.gallery.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.EmptyState
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.family.ui.input.literalDigit
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import java.time.Clock

data class SearchCallbacks(
    val onQueryChange: (String) -> Unit,
    val onOpenResult: (MediaItem) -> Unit,
    val onDetails: (MediaItem) -> Unit,
    val onClose: () -> Unit,
    val onRetry: () -> Unit = {},
)

internal enum class SearchBackAction {
    HideIme,
    FocusField,
    Close,
}

/**
 * The physical Back policy. The IME's real visibility is the only signal that
 * matters; [fieldFocused] is kept so the contract reads as the screen's three
 * states even though both non-result cases close once the IME is gone.
 */
internal fun searchBackAction(
    imeVisible: Boolean,
    resultsFocused: Boolean,
    fieldFocused: Boolean,
): SearchBackAction = when {
    imeVisible -> SearchBackAction.HideIme
    resultsFocused -> SearchBackAction.FocusField
    else -> SearchBackAction.Close
}

/**
 * Search owns the text field until Down (or OK/IME Search) hands focus to the
 * results. The field types digits itself because a T9 IME otherwise remaps them
 * to letters. Physical Back hides the IME first and closes second; the tappable
 * Back hint also erases the draft, standing in for the IME's backspace.
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    callbacks: SearchCallbacks,
    modifier: Modifier = Modifier,
    controller: AppController? = null,
    clock: Clock = Clock.systemDefaultZone(),
) {
    val fieldFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val textState = rememberTextFieldState(state.query)
    val imeVisible = WindowInsets.isImeVisible
    var lastReported by remember { mutableStateOf(state.query) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var fieldFocused by remember { mutableStateOf(false) }
    var resultsFocused by remember { mutableStateOf(false) }
    val selectedResult = state.results.getOrNull(selected)
    val latestSelectedResult by rememberUpdatedState(selectedResult)
    val latestResultsFocused by rememberUpdatedState(resultsFocused)
    val latestCallbacks by rememberUpdatedState(callbacks)
    val keyOwner = remember { Any() }

    LaunchedEffect(Unit) {
        fieldFocus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(state.query) {
        // Only an external change (restore or clear) may rewrite the field.
        // A stale query callback must never undo keys typed after it.
        if (state.query != lastReported) {
            textState.setTextAndPlaceCursorAtEnd(state.query)
            lastReported = state.query
        }
    }
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }.collect { text ->
            if (text != lastReported) {
                lastReported = text
                callbacks.onQueryChange(text)
            }
        }
    }
    LaunchedEffect(state.results) {
        if (selected !in state.results.indices) selected = 0
    }
    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                if (!latestResultsFocused) return@setKeyOverride false
                when (key) {
                    HardwareKey.Call -> latestSelectedResult?.let {
                        latestCallbacks.onOpenResult(it)
                        true
                    } ?: false

                    HardwareKey.Star -> latestSelectedResult?.let {
                        latestCallbacks.onDetails(it)
                        true
                    } ?: false

                    HardwareKey.Pound -> false
                }
            }
        }
        onDispose {
            controller?.clearKeyOverride(keyOwner)
            controller?.hardwareShortcutsEnabled = true
        }
    }

    fun hideIme() {
        keyboard?.hide()
    }

    fun moveToResults() {
        hideIme()
        resultsFocus.requestFocus()
    }

    fun moveToField() {
        fieldFocus.requestFocus()
        keyboard?.show()
    }

    fun eraseLast() {
        val selection = textState.selection
        val start = selection.min
        val end = selection.max
        if (start == end && start == 0) return
        val replaceStart = if (start == end) start - 1 else start
        textState.edit { replace(replaceStart, end, "") }
    }

    BackHandler {
        when (searchBackAction(imeVisible, resultsFocused, fieldFocused)) {
            SearchBackAction.HideIme -> hideIme()
            SearchBackAction.FocusField -> moveToField()
            SearchBackAction.Close -> callbacks.onClose()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            // The root supplies the top/horizontal safe-drawing inset and the
            // hint bar owns the bottom, including the T9 IME. Padding the whole
            // screen for the IME would lift the bar off the root bottom.
            .testTag("search-screen"),
    ) {
        ScreenHeader(title = stringResource(R.string.title_search))
        OutlinedTextField(
            state = textState,
            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
            label = { Text(stringResource(R.string.search_field_label)) },
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = KeyboardActionHandler { moveToResults() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .focusRequester(fieldFocus)
                .onFocusChanged { focusState ->
                    fieldFocused = focusState.isFocused
                    controller?.hardwareShortcutsEnabled = !focusState.isFocused
                }
                .onPreviewKeyEvent { event ->
                    val digit = event.key.literalDigit()
                    if (digit != null) {
                        // Consume both the press and release so the IME never
                        // sees a digit it would turn into a T9 letter.
                        if (event.type == KeyEventType.KeyDown &&
                            isInitialPress(event.nativeKeyEvent.repeatCount)
                        ) {
                            val selection = textState.selection
                            textState.edit {
                                replace(selection.min, selection.max, digit.toString())
                            }
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> {
                            moveToResults()
                            true
                        }

                        Key.DirectionCenter, Key.Enter -> {
                            if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                moveToResults()
                            }
                            true
                        }

                        else -> false
                    }
                }
                .testTag("search-field"),
        )

        MediaUnavailableBanner(visible = state.unavailable, onRetry = callbacks.onRetry)

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val selectedResult = state.results.getOrNull(selected)
            DpadList(
                items = state.results,
                keyOf = { it.uri },
                selectedIndex = selected,
                onSelectedIndexChange = { selected = it },
                onConfirm = callbacks.onOpenResult,
                focusRequester = resultsFocus,
                autoFocus = false,
                wrapUp = false,
                numberedItems = minOf(state.results.size, 9),
                onVerticalMove = { index, down ->
                    if (!down && index == 0) {
                        moveToField()
                        true
                    } else {
                        false
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search-results")
                    .onFocusChanged { focusState ->
                        resultsFocused = focusState.isFocused
                        if (focusState.isFocused) {
                            controller?.hardwareShortcutsEnabled = true
                        }
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Call -> {
                                if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                    selectedResult?.let(callbacks.onOpenResult)
                                }
                                true
                            }

                            Key.Multiply -> {
                                if (isInitialPress(event.nativeKeyEvent.repeatCount)) {
                                    selectedResult?.let(callbacks.onDetails)
                                }
                                true
                            }

                            else -> false
                        }
                    },
                row = { item, focused ->
                    SearchResultRow(
                        item = item,
                        number = state.results.indexOf(item),
                        focused = focused,
                        clock = clock,
                        onClick = { callbacks.onOpenResult(item) },
                    )
                },
            )

            when {
                state.searching -> CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag("search-loading"),
                )

                state.unavailable -> Unit

                state.results.isEmpty() -> EmptyState(
                    title = stringResource(
                        if (state.query.isBlank()) {
                            R.string.search_start
                        } else {
                            R.string.search_empty
                        },
                    ),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        HintBar(
            hints = if (fieldFocused) {
                buildList {
                    add(
                        Hint(
                            key = "▼",
                            label = stringResource(R.string.hint_results),
                            onClick = ::moveToResults,
                        ),
                    )
                    if (textState.text.isNotEmpty()) {
                        add(
                            Hint(
                                key = "Back",
                                label = stringResource(R.string.hint_erase),
                                onClick = ::eraseLast,
                            ),
                        )
                    }
                }
            } else {
                buildList {
                    state.results.getOrNull(selected)?.let { item ->
                        add(
                            Hint(
                                key = "*",
                                label = stringResource(R.string.actions_details),
                                onClick = { callbacks.onDetails(item) },
                            ),
                        )
                    }
                    add(
                        Hint(
                            key = "Back",
                            label = stringResource(R.string.hint_field),
                            onClick = ::moveToField,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun SearchResultRow(
    item: MediaItem,
    number: Int,
    focused: Boolean,
    clock: Clock,
    onClick: () -> Unit,
) {
    FocusableRow(
        focused = focused,
        shortcutNumber = shortcutNumberFor(number),
        hideShortcutSemantics = true,
        onClick = onClick,
    ) {
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.numberedSemantics(number, item.name),
        )
        Row {
            Text(
                text = Formatters.date(item.timelineAtEpochSec, clock),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.search_result_separator),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Text(
                text = stringResource(
                    if (item.type == MediaType.VIDEO) {
                        R.string.media_video
                    } else {
                        R.string.media_photo
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SearchRoute(
    onClose: () -> Unit,
    onOpen: (MediaItem, String) -> Unit,
    onDetails: (MediaItem) -> Unit,
    controller: AppController? = null,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        callbacks = SearchCallbacks(
            onQueryChange = viewModel::onQueryChange,
            onOpenResult = { item -> onOpen(item, state.query) },
            onDetails = onDetails,
            onClose = {
                viewModel.clear()
                onClose()
            },
            onRetry = viewModel::retry,
        ),
        controller = controller,
    )
}
