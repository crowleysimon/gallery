package com.crowleysimon.gallery.ui.components

import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crowleysimon.family.ui.components.Keycap

data class NumberedMenuEntry(
    @StringRes val label: Int,
    val onSelect: () -> Unit,
)

/**
 * The modal numbered menu shared by the selection menu and the album actions.
 * It owns focus and Back; choosing an entry closes the dialog before running
 * the action so a navigation callback never leaves a dialog on screen.
 */
@Composable
fun NumberedMenuDialog(
    title: String,
    entries: List<NumberedMenuEntry>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "numbered-menu",
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = modifier.widthIn(min = 240.dp).fillMaxWidth(),
        ) {
            NumberedMenuBody(
                title = title,
                entries = entries,
                onDismiss = onDismiss,
                testTag = testTag,
            )
        }
    }
}

/**
 * An in-composition numbered menu for screens that must keep their live content
 * composed underneath (the viewer's player and loaded sequence). It is not a
 * dialog window, so it needs an explicit Back/Cancel hint and its host's Back
 * handling to leave.
 */
@Composable
fun NumberedMenuOverlay(
    title: String,
    entries: List<NumberedMenuEntry>,
    onDismiss: () -> Unit,
    cancelLabel: String,
    modifier: Modifier = Modifier,
    testTag: String = "numbered-menu",
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = modifier
                .padding(24.dp)
                .widthIn(min = 240.dp)
                .fillMaxWidth(),
        ) {
            NumberedMenuBody(
                title = title,
                entries = entries,
                onDismiss = onDismiss,
                testTag = testTag,
                footer = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("numbered-menu-cancel"),
                    ) {
                        Keycap(label = "Back")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = cancelLabel,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun NumberedMenuBody(
    title: String,
    entries: List<NumberedMenuEntry>,
    onDismiss: () -> Unit,
    testTag: String,
    footer: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val visible = entries.take(MAX_MENU_ITEMS)
        var selected by remember(visible.size) { mutableIntStateOf(0) }
        DpadList(
            items = visible,
            keyOf = { it.label },
            selectedIndex = selected,
            onSelectedIndexChange = { selected = it },
            onConfirm = { entry ->
                onDismiss()
                entry.onSelect()
            },
            numberedItems = visible.size,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            row = { entry, focused ->
                val index = visible.indexOf(entry)
                val label = stringResource(entry.label)
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcutNumberFor(index),
                    hideShortcutSemantics = true,
                    onClick = {
                        onDismiss()
                        entry.onSelect()
                    },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.numberedSemantics(index, label),
                    )
                }
            },
        )
        footer?.invoke()
    }
}

private const val MAX_MENU_ITEMS = 9
