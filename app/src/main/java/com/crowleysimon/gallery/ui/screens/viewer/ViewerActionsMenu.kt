package com.crowleysimon.gallery.ui.screens.viewer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.ui.components.NumberedMenuEntry
import com.crowleysimon.gallery.ui.components.NumberedMenuOverlay

/**
 * The viewer's actions overlay. It stays in composition rather than becoming a
 * dialog window or a pushed route: leaving composition would dispose the player
 * and the viewer's loaded sequence.
 */
@Composable
internal fun ViewerActionsMenu(
    isFavorite: Boolean,
    isVideo: Boolean,
    isExternal: Boolean = false,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDetails: () -> Unit,
    onSlideshow: () -> Unit,
    onRotate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = buildList {
        if (!isExternal) {
            add(
                NumberedMenuEntry(
                    label = if (isFavorite) R.string.actions_unfavorite else R.string.actions_favorite,
                    onSelect = onToggleFavorite,
                ),
            )
        }
        add(NumberedMenuEntry(R.string.actions_share, onSelect = onShare))
        if (!isExternal) {
            add(NumberedMenuEntry(R.string.actions_delete, onSelect = onDelete))
        }
        add(NumberedMenuEntry(R.string.actions_details, onSelect = onDetails))
        if (!isVideo && !isExternal) {
            add(NumberedMenuEntry(R.string.actions_slideshow, onSelect = onSlideshow))
        }
        if (!isVideo) {
            add(NumberedMenuEntry(R.string.actions_rotate, onSelect = onRotate))
        }
    }
    NumberedMenuOverlay(
        title = stringResource(R.string.title_actions),
        entries = entries,
        onDismiss = onDismiss,
        cancelLabel = stringResource(R.string.common_cancel),
        testTag = "viewer-actions-dialog",
    )
}
