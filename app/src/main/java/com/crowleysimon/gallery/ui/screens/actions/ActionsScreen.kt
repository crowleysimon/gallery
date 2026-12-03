package com.crowleysimon.gallery.ui.screens.actions

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.MutedText
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.gallery.ui.nav.ActionsSource

data class ActionsCallbacks(
    val onToggleFavorite: () -> Unit,
    val onShare: (List<String>) -> Unit,
    val onDelete: (List<String>) -> Unit,
    val onDetails: (String) -> Unit,
    val onSelect: (String) -> Unit,
    val onClose: () -> Unit,
    val onSlideshow: (String) -> Unit = {},
    val onSortFilter: () -> Unit = {},
    val onSettings: () -> Unit = {},
)

private enum class ActionKind {
    Slideshow,
    Favorite,
    Unfavorite,
    Share,
    Delete,
    Details,
    Select,
    SortFilter,
    Settings,
}

private data class ActionEntry(
    val kind: ActionKind,
    @StringRes val label: Int,
)

/**
 * The grid's full-screen numbered actions menu. Entries are conditional on the
 * source: a single item can be favorited, opened in Details or selected; a
 * batch can only be shared or deleted.
 */
@Composable
fun ActionsScreen(
    state: ActionsUiState,
    callbacks: ActionsCallbacks,
    modifier: Modifier = Modifier,
    allowSelect: Boolean = true,
    allowSortFilter: Boolean = true,
) {
    BackHandler(onBack = callbacks.onClose)
    val entries = remember(state.items, state.favorite, allowSelect, allowSortFilter) {
        buildList {
            if (state.items.isEmpty()) {
                // The empty-library menu: global routes stay reachable so a
                // filter cannot dead-end the app, but there is nothing to
                // share, delete, favorite, select or open in Details.
                if (allowSortFilter) {
                    add(ActionEntry(ActionKind.SortFilter, R.string.actions_sort_filter))
                }
                add(ActionEntry(ActionKind.Settings, R.string.title_settings))
                return@buildList
            }
            if (state.items.singleOrNull()?.type == MediaType.IMAGE) {
                add(ActionEntry(ActionKind.Slideshow, R.string.actions_slideshow))
            }
            if (state.items.size == 1) {
                add(
                    ActionEntry(
                        kind = if (state.favorite) ActionKind.Unfavorite else ActionKind.Favorite,
                        label = if (state.favorite) {
                            R.string.actions_unfavorite
                        } else {
                            R.string.actions_favorite
                        },
                    ),
                )
            }
            add(ActionEntry(ActionKind.Share, R.string.actions_share))
            add(ActionEntry(ActionKind.Delete, R.string.actions_delete))
            if (state.items.size == 1) {
                add(ActionEntry(ActionKind.Details, R.string.actions_details))
                // Albums, album contents and Favorites do not implement
                // selection mode yet, so they must not offer a dead Select.
                if (allowSelect) add(ActionEntry(ActionKind.Select, R.string.actions_select))
            }
            if (allowSortFilter) {
                add(ActionEntry(ActionKind.SortFilter, R.string.actions_sort_filter))
            }
            add(ActionEntry(ActionKind.Settings, R.string.title_settings))
        }.take(MAX_ACTIONS)
    }
    var selected by remember(entries) { mutableIntStateOf(0) }

    fun run(entry: ActionEntry) {
        val uris = state.items.map { it.uri }
        when (entry.kind) {
            ActionKind.Slideshow -> state.items.singleOrNull()
                ?.takeIf { it.type == MediaType.IMAGE }
                ?.let { callbacks.onSlideshow(it.uri) }

            ActionKind.Favorite, ActionKind.Unfavorite -> callbacks.onToggleFavorite()
            ActionKind.Share -> callbacks.onShare(uris)
            ActionKind.Delete -> callbacks.onDelete(uris)
            ActionKind.Details -> state.items.singleOrNull()?.let { callbacks.onDetails(it.uri) }
            ActionKind.Select -> state.items.singleOrNull()?.let { callbacks.onSelect(it.uri) }
            ActionKind.SortFilter -> callbacks.onSortFilter()
            ActionKind.Settings -> callbacks.onSettings()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("actions-screen"),
    ) {
        ScreenHeader(title = stringResource(R.string.title_actions))
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val vanished = state.items.isEmpty() && state.requestedCount > 0
            if (vanished) {
                MutedText(
                    text = stringResource(R.string.actions_unavailable),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .testTag("actions-unavailable"),
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .testTag("actions-loading"),
                    )

                    entries.isEmpty() -> MutedText(
                        text = stringResource(R.string.actions_unavailable),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    )

                    else -> DpadList(
                        items = entries,
                        keyOf = { it.kind },
                        selectedIndex = selected,
                        onSelectedIndexChange = { selected = it },
                        onConfirm = ::run,
                        numberedItems = entries.size,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("actions-list"),
                        row = { entry, focused ->
                            val index = entries.indexOf(entry)
                            val label = stringResource(entry.label)
                            FocusableRow(
                                focused = focused,
                                shortcutNumber = shortcutNumberFor(index),
                                hideShortcutSemantics = true,
                                onClick = { run(entry) },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.numberedSemantics(index, label),
                                )
                            }
                        },
                    )
                }
            }
        }
        HintBar(hints = emptyList())
    }
}

@Composable
fun ActionsRoute(
    source: ActionsSource,
    onShare: (List<String>) -> Unit,
    onDelete: (List<String>) -> Unit,
    onDetails: (String) -> Unit,
    onClose: () -> Unit,
    onSlideshow: (String) -> Unit = {},
    onSortFilter: () -> Unit = {},
    onSettings: () -> Unit = {},
    viewModel: ActionsViewModel = hiltViewModel(),
) {
    androidx.compose.runtime.LaunchedEffect(source) { viewModel.start(source.uris) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    ActionsScreen(
        state = state,
        allowSelect = source.allowSelect,
        allowSortFilter = source.allowSortFilter,
        callbacks = ActionsCallbacks(
            onToggleFavorite = {
                viewModel.toggleFavorite()
                onClose()
            },
            onShare = { uris ->
                onShare(uris)
                onClose()
            },
            onDelete = { uris ->
                onDelete(uris)
                onClose()
            },
            onDetails = onDetails,
            onSelect = { uri ->
                viewModel.select(uri)
                onClose()
            },
            onSlideshow = onSlideshow,
            onSortFilter = onSortFilter,
            onSettings = onSettings,
            onClose = onClose,
        ),
    )
}

private const val MAX_ACTIONS = 9
