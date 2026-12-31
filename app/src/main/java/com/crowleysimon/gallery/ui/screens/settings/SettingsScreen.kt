package com.crowleysimon.gallery.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowleysimon.gallery.BuildConfig
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.components.Softkey
import com.crowleysimon.family.ui.components.SoftkeyBar
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.gallery.ui.screens.sortfilter.label

data class SettingsCallbacks(
    val onAdjustGridColumns: (Int) -> Unit,
    val onAdjustSlideshow: (Int) -> Unit,
    val onAdjustSort: (Int) -> Unit,
    val onAdjustFilter: (Int) -> Unit,
    val onAdjustHintBar: (Int) -> Unit,
    val onFollowFamily: () -> Unit = {},
    val onRequestAccess: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onClose: () -> Unit,
)

private sealed interface SettingsEntry {
    val key: String

    data class Choice(
        override val key: String,
        val label: String,
        val value: String,
        val adjust: (Int) -> Unit,
    ) : SettingsEntry

    data class Action(
        override val key: String,
        val label: String,
        val run: () -> Unit,
    ) : SettingsEntry

    data class Info(
        override val key: String,
        val label: String,
        val value: String,
    ) : SettingsEntry
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = callbacks.onClose)
    var selected by rememberSaveable { mutableIntStateOf(0) }

    val entries = buildList {
        add(
            SettingsEntry.Choice(
                key = "columns",
                label = stringResource(R.string.settings_grid_columns),
                value = stringResource(
                    R.string.settings_grid_columns_value,
                    state.gridColumns,
                ),
                adjust = callbacks.onAdjustGridColumns,
            ),
        )
        add(
            SettingsEntry.Choice(
                key = "slideshow",
                label = stringResource(R.string.settings_slideshow_interval),
                value = stringResource(
                    R.string.settings_seconds_value,
                    state.slideshowSeconds,
                ),
                adjust = callbacks.onAdjustSlideshow,
            ),
        )
        add(
            SettingsEntry.Choice(
                key = "sort",
                label = stringResource(R.string.settings_sort),
                value = stringResource(state.sort.label()),
                adjust = callbacks.onAdjustSort,
            ),
        )
        add(
            SettingsEntry.Choice(
                key = "filter",
                label = stringResource(R.string.settings_filter),
                value = stringResource(state.filter.label()),
                adjust = callbacks.onAdjustFilter,
            ),
        )
        add(
            SettingsEntry.Choice(
                key = "hintBar",
                label = stringResource(R.string.settings_hint_bar),
                value = stringResource(state.hintBarStyle.label()),
                adjust = callbacks.onAdjustHintBar,
            ),
        )
        add(
            SettingsEntry.Info(
                key = "access",
                label = stringResource(R.string.settings_access),
                value = stringResource(state.access.label()),
            ),
        )
        if (state.access == AccessState.Partial) {
            add(
                SettingsEntry.Action(
                    key = "selectMore",
                    label = stringResource(R.string.settings_select_more),
                    run = callbacks.onRequestAccess,
                ),
            )
        }
        if (state.access != AccessState.Full) {
            add(
                SettingsEntry.Action(
                    key = "openSettings",
                    label = stringResource(R.string.settings_open_app_settings),
                    run = callbacks.onOpenSettings,
                ),
            )
        }
        add(
            SettingsEntry.Info(
                key = "about",
                label = stringResource(R.string.settings_about),
                value = stringResource(R.string.settings_about_value),
            ),
        )
        add(
            SettingsEntry.Info(
                key = "privacy",
                label = stringResource(R.string.settings_privacy),
                value = stringResource(R.string.settings_privacy_value),
            ),
        )
        add(
            SettingsEntry.Info(
                key = "version",
                label = stringResource(R.string.settings_version),
                value = BuildConfig.VERSION_NAME,
            ),
        )
        if (state.canFollowFamily) {
            add(
                SettingsEntry.Action(
                    key = "followFamily",
                    label = stringResource(R.string.settings_follow_family),
                    run = callbacks.onFollowFamily,
                ),
            )
        }
    }

    LaunchedEffect(entries.size) {
        if (selected > entries.lastIndex) selected = entries.lastIndex.coerceAtLeast(0)
    }
    val selectedEntry = entries.getOrNull(selected)

    fun run(entry: SettingsEntry) {
        when (entry) {
            is SettingsEntry.Choice -> entry.adjust(1)
            is SettingsEntry.Action -> entry.run()
            is SettingsEntry.Info -> Unit
        }
    }

    fun adjust(delta: Int) {
        (selectedEntry as? SettingsEntry.Choice)?.adjust?.invoke(delta)
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_settings))
        DpadList(
            items = entries,
            keyOf = { it.key },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = ::run,
            onHorizontal = { direction ->
                adjust(direction)
                selectedEntry is SettingsEntry.Choice
            },
            numberedItems = entries.size.coerceAtMost(9),
            modifier = Modifier
                .weight(1f)
                .testTag("settings-list"),
            row = { entry, focused ->
                val index = entries.indexOf(entry)
                val label = when (entry) {
                    is SettingsEntry.Choice -> entry.label
                    is SettingsEntry.Action -> entry.label
                    is SettingsEntry.Info -> entry.label
                }
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcutNumberFor(index),
                    hideShortcutSemantics = true,
                    onClick = { run(entry) },
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .weight(1f)
                                .numberedSemantics(index, label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val value = when (entry) {
                            is SettingsEntry.Choice -> entry.value
                            is SettingsEntry.Info -> entry.value
                            is SettingsEntry.Action -> null
                        }
                        value?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
        )
        SoftkeyBar(
            center = if (selectedEntry is SettingsEntry.Choice) {
                Softkey(
                    key = "◀▶",
                    label = stringResource(R.string.hint_adjust),
                    onClick = { adjust(1) },
                )
            } else null,
        )
    }
}

@Composable
fun SettingsRoute(
    onRequestAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        callbacks = SettingsCallbacks(
            onAdjustGridColumns = viewModel::adjustGridColumns,
            onAdjustSlideshow = viewModel::adjustSlideshowSeconds,
            onAdjustSort = viewModel::adjustSort,
            onAdjustFilter = viewModel::adjustFilter,
            onAdjustHintBar = viewModel::adjustHintBarStyle,
            onFollowFamily = viewModel::clearAppearanceOverrides,
            onRequestAccess = onRequestAccess,
            onOpenSettings = onOpenSettings,
            onClose = onClose,
        ),
    )
}

@StringRes
internal fun HintBarStyle.label(): Int = when (this) {
    HintBarStyle.FULL -> R.string.hint_bar_full
    HintBarStyle.COMPACT -> R.string.hint_bar_compact
    HintBarStyle.OFF -> R.string.hint_bar_off
}

@StringRes
internal fun AccessState.label(): Int = when (this) {
    AccessState.Full -> R.string.access_full
    AccessState.Partial -> R.string.access_partial
    AccessState.Denied -> R.string.access_denied
    AccessState.NotRequested -> R.string.access_not_requested
}
