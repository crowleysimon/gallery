package com.crowleysimon.gallery.ui.screens.viewer

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.ZoomRules
import com.crowleysimon.family.ui.input.isInitialPress
import com.crowleysimon.gallery.ui.components.MediaUnavailableBanner
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Screen
import java.time.Clock
import kotlin.math.roundToInt

data class ViewerCallbacks(
    val close: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val toggleZoom: () -> Unit,
    val pan: (Float, Float, Float, Float, Float, Float) -> Unit,
    val rotate: () -> Unit,
    val toggleChrome: () -> Unit,
    val toggleSlideshow: () -> Unit,
    val toggleFavorite: () -> Unit,
    val onAnyKey: () -> Unit,
    val togglePlayPause: () -> Unit,
    val seekBy: (Long) -> Unit,
    val onShare: (String) -> Unit,
    val onDelete: (String) -> Unit,
    val onDetails: (String) -> Unit,
    val onSearch: () -> Unit = {},
)

@Composable
fun ViewerRoute(
    screen: Screen.Viewer,
    controller: AppController,
    onClose: () -> Unit,
    onShare: (List<String>) -> Unit,
    onDelete: (List<String>) -> Unit,
    onDetails: (String) -> Unit,
    onSearch: (String) -> Unit = {},
    // Deliberately unkeyed: only one viewer is composed at a time and the
    // custom navigator has no NavBackStackEntry to clear a keyed VM. A key per
    // photo would pin one Activity-scoped VM (and its loaded prefix) per route
    // forever. `start()` resets this VM on every entry instead.
    viewModel: ViewerViewModel = hiltViewModel(),
) {
    // The route's screen still names the originally opened item. Keep the item
    // the viewer actually navigated to in saveable state so recreation starts
    // there, not back at the first item.
    var currentUri by rememberSaveable(screen.saveKey()) { mutableStateOf(screen.uri) }
    var startApplied by remember(screen.saveKey()) { mutableStateOf(false) }
    LaunchedEffect(screen.saveKey()) {
        startApplied = false
        viewModel.start(
            source = ViewerSource.parse(screen.source.raw),
            startUri = currentUri,
            autoplayVideo = screen.autoplayVideo,
            startSlideshow = screen.startSlideshow,
        )
        startApplied = true
    }

    DisposableEffect(screen.saveKey()) {
        onDispose {
            // Invalidate in-flight loads/pages, stop the show and release the
            // player; a slow repository must not start playback off-screen.
            viewModel.dispose()
        }
    }
    // Returning to the foreground keeps the media ready but paused and stops
    // any running slideshow; only route disposal releases the player.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.pauseVideo()
        viewModel.stopSlideshow()
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val player by viewModel.currentVideoPlayer.collectAsStateWithLifecycle()
    LaunchedEffect(state.item?.uri) {
        state.item?.uri?.let { currentUri = it }
    }
    LaunchedEffect(startApplied, state.loading, state.item) {
        if (!startApplied) return@LaunchedEffect
        // The collected snapshot can still be the pre-start value for a frame
        // (most visibly after an activity recreation, when the retained view
        // model was just disposed and start() has not been folded back into
        // composition yet). Closing on that stale null would pop a viewer the
        // navigator just restored, so trust the view model's current value.
        val current = viewModel.state.value
        if (!current.loading && current.item == null && !current.unavailable) onClose()
    }

    ViewerScreen(
        state = state,
        callbacks = ViewerCallbacks(
            close = onClose,
            next = viewModel::next,
            previous = viewModel::previous,
            toggleZoom = viewModel::toggleZoom,
            pan = viewModel::pan,
            rotate = viewModel::rotate,
            toggleChrome = viewModel::toggleChrome,
            toggleSlideshow = viewModel::toggleSlideshow,
            toggleFavorite = viewModel::toggleFavorite,
            onAnyKey = viewModel::onAnyKey,
            togglePlayPause = viewModel::togglePlayPause,
            seekBy = viewModel::seekBy,
            onShare = { uri -> onShare(listOf(uri)) },
            onDelete = { uri -> onDelete(listOf(uri)) },
            onDetails = onDetails,
            onSearch = { onSearch(currentUri) },
        ),
        controller = controller,
        onRetry = viewModel::retry,
        videoSurface = { surfaceModifier ->
            (player as? ExoVideoPlayer)?.let { exo ->
                ExoVideoSurface(player = exo.player, modifier = surfaceModifier)
            }
        },
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun ExoVideoSurface(player: Player, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        update = { view -> view.player = player },
        onRelease = { view -> view.player = null },
        modifier = modifier,
    )
}

/**
 * Full-screen photo and video viewer. The root owns the D-pad so focus never
 * has to move between the media and its chrome. Call/Star/Pound are routed
 * through [AppController] while this composable is on screen.
 */
@Composable
fun ViewerScreen(
    state: ViewerUiState,
    callbacks: ViewerCallbacks,
    modifier: Modifier = Modifier,
    controller: AppController? = null,
    clock: Clock = Clock.systemDefaultZone(),
    onRetry: () -> Unit = {},
    videoSurface: @Composable (Modifier) -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    val keyOwner = remember { Any() }
    val latestState by rememberUpdatedState(state)
    val latestCallbacks by rememberUpdatedState(callbacks)
    var actionsOpen by remember { mutableStateOf(false) }
    val latestActionsOpen by rememberUpdatedState(actionsOpen)
    val view = LocalView.current

    fun openActions() {
        if (state.item == null) return
        actionsOpen = true
    }

    // Keep the panel awake while a video plays or a slideshow runs.
    SideEffect { view.keepScreenOn = state.video.isPlaying || state.slideshow }
    DisposableEffect(view) {
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(controller) {
        if (controller != null) {
            controller.setKeyOverride(keyOwner) { key ->
                if (latestActionsOpen) {
                    // The dialog owns the interaction. Swallow global hardware
                    // keys so they cannot act on the viewer behind it.
                    when (key) {
                        HardwareKey.Call, HardwareKey.Star, HardwareKey.Pound -> true
                    }
                } else {
                    when (key) {
                        HardwareKey.Call -> {
                            if (latestState.item?.type == MediaType.VIDEO) {
                                latestCallbacks.togglePlayPause()
                            } else {
                                latestCallbacks.toggleSlideshow()
                            }
                            true
                        }

                        HardwareKey.Pound -> {
                            if (latestState.item == null) {
                                false
                            } else {
                                latestCallbacks.onAnyKey()
                                latestCallbacks.onSearch()
                                true
                            }
                        }

                        HardwareKey.Star -> {
                            if (latestState.item == null) {
                                false
                            } else {
                                if (latestState.slideshow) latestCallbacks.onAnyKey()
                                actionsOpen = true
                                true
                            }
                        }
                    }
                }
            }
        }
        onDispose { controller?.clearKeyOverride(keyOwner) }
    }

    BackHandler {
        when {
            actionsOpen -> {
                actionsOpen = false
                focusRequester.requestFocus()
            }

            latestState.slideshow -> latestCallbacks.onAnyKey()
            else -> latestCallbacks.close()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val viewportWidth = constraints.maxWidth.toFloat()
        val viewportHeight = constraints.maxHeight.toFloat()
        val item = state.item
        val context = LocalContext.current
        val request = remember(item?.uri, viewportWidth, viewportHeight) {
            item?.takeIf { it.type == MediaType.IMAGE }?.let { media ->
                ImageRequest.Builder(context)
                    .data(media.uri)
                    .size(
                        (viewportWidth * 2f).roundToInt().coerceAtLeast(1),
                        (viewportHeight * 2f).roundToInt().coerceAtLeast(1),
                    )
                    .build()
            }
        }
        val painter = rememberAsyncImagePainter(model = request)

        // Coil's decoded size already honours EXIF orientation. MediaStore's
        // width/height is only a fallback for the first frame before the
        // painter resolves.
        val intrinsicSize = painter.intrinsicSize
        val intrinsicUsable = intrinsicSize.isSpecified &&
            intrinsicSize.width.isFinite() &&
            intrinsicSize.height.isFinite() &&
            intrinsicSize.width > 0f &&
            intrinsicSize.height > 0f
        val imageWidth = if (intrinsicUsable) {
            intrinsicSize.width
        } else {
            item?.width?.toFloat() ?: 0f
        }
        val imageHeight = if (intrinsicUsable) {
            intrinsicSize.height
        } else {
            item?.height?.toFloat() ?: 0f
        }
        val fit = remember(
            imageWidth,
            imageHeight,
            viewportWidth,
            viewportHeight,
            state.rotationQuarterTurns,
        ) {
            ViewerGeometry.fit(
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                quarterTurns = state.rotationQuarterTurns,
            )
        }
        val panStepX = (viewportWidth / 4f).coerceAtLeast(1f)
        val panStepY = (viewportHeight / 4f).coerceAtLeast(1f)
        var focusRequested by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("viewer-root")
                .focusRequester(focusRequester)
                .onPlaced {
                    if (!focusRequested) {
                        focusRequested = true
                        focusRequester.requestFocus()
                    }
                }
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (actionsOpen) return@onPreviewKeyEvent false
                    handleViewerKey(
                        event = event,
                        state = state,
                        callbacks = callbacks,
                        viewportWidth = viewportWidth,
                        viewportHeight = viewportHeight,
                        imageWidth = fit.visibleWidth,
                        imageHeight = fit.visibleHeight,
                        panStepX = panStepX,
                        panStepY = panStepY,
                        onActions = ::openActions,
                    )
                },
        ) {
            MediaUnavailableBanner(
                visible = state.unavailable,
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (item != null) {
                val video = item.type == MediaType.VIDEO
                if (video) {
                    videoSurface(Modifier.fillMaxSize())
                } else {
                    ViewerImage(
                        painter = painter,
                        item = item,
                        state = state,
                        layerScale = fit.layerScale,
                    )
                }
                if (video || state.chromeVisible) {
                    ViewerHeader(
                        item = item,
                        clock = clock,
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                }
                if (video) {
                    if (state.video.error) {
                        Text(
                            text = stringResource(R.string.video_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .testTag("video-error")
                                .background(
                                    color = Color.Black.copy(alpha = 0.68f),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    // Video has no chrome toggle, so the transport is always
                    // the honest key map even if a stale state says otherwise.
                    // The actions dialog owns the interaction and hides it.
                    if (!actionsOpen) {
                        VideoTransport(
                            state = state.video,
                            hintBar = {
                                ViewerHintBar(
                                    slideshow = false,
                                    zoomed = false,
                                    callbacks = callbacks,
                                    onPanTap = {},
                                    video = true,
                                    videoPlaying = state.video.playWhenReady &&
                                        !state.video.ended,
                                    showMore = true,
                                    onMore = ::openActions,
                                    isExternal = state.isExternal,
                                )
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                } else {
                    // The hint bar is the slideshow's transport, so it stays up
                    // while the header hides with the rest of the chrome.
                    if (!actionsOpen && (state.chromeVisible || state.slideshow)) {
                        ViewerHintBar(
                            slideshow = state.slideshow,
                            zoomed = state.zoom.scale > 1f,
                            callbacks = callbacks,
                            onPanTap = {
                                callbacks.pan(
                                    -panStepX,
                                    0f,
                                    viewportWidth,
                                    viewportHeight,
                                    fit.visibleWidth,
                                    fit.visibleHeight,
                                )
                            },
                            showMore = !state.slideshow,
                            onMore = ::openActions,
                            isExternal = state.isExternal,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }

        val current = state.item
        if (actionsOpen && current != null) {
            ViewerActionsMenu(
                isFavorite = state.isFavorite,
                isVideo = current.type == MediaType.VIDEO,
                isExternal = state.isExternal,
                onToggleFavorite = callbacks.toggleFavorite,
                onShare = { callbacks.onShare(current.uri) },
                onDelete = { callbacks.onDelete(current.uri) },
                onDetails = { callbacks.onDetails(current.uri) },
                onSlideshow = callbacks.toggleSlideshow,
                onRotate = callbacks.rotate,
                onDismiss = {
                    actionsOpen = false
                    focusRequester.requestFocus()
                },
            )
        }
    }
}

@Composable
private fun ViewerImage(
    painter: Painter,
    item: MediaItem,
    state: ViewerUiState,
    layerScale: Float,
) {
    Image(
        painter = painter,
        contentDescription = item.name,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .testTag("viewer-image")
            .graphicsLayer {
                // The layer contains the unrotated Fit image. Scale it down by
                // the rotation fit, then apply the user's zoom on top.
                scaleX = state.zoom.scale * layerScale
                scaleY = state.zoom.scale * layerScale
                translationX = state.zoom.offsetX
                translationY = state.zoom.offsetY
                rotationZ = 90f * state.rotationQuarterTurns
            },
    )
}

private fun handleViewerKey(
    event: KeyEvent,
    state: ViewerUiState,
    callbacks: ViewerCallbacks,
    viewportWidth: Float,
    viewportHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    panStepX: Float,
    panStepY: Float,
    onActions: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val initial = isInitialPress(event.nativeKeyEvent.repeatCount)
    val video = state.item?.type == MediaType.VIDEO
    val zoomed = state.zoom.scale > 1f
    val slideshow = state.slideshow

    if (video) {
        return when (event.key) {
            Key.DirectionLeft -> {
                callbacks.seekBy(-10_000)
                true
            }

            Key.DirectionRight -> {
                callbacks.seekBy(10_000)
                true
            }

            Key.DirectionUp -> {
                callbacks.previous()
                true
            }

            Key.DirectionDown -> {
                callbacks.next()
                true
            }

            Key.DirectionCenter, Key.Enter -> {
                if (initial) callbacks.togglePlayPause()
                true
            }

            Key.Call -> {
                if (initial) callbacks.togglePlayPause()
                true
            }

            // `#` keeps its family-wide Search role on video too.
            Key.Pound -> {
                if (initial) callbacks.onSearch()
                true
            }

            Key.Multiply -> {
                if (initial) {
                    callbacks.onAnyKey()
                    onActions()
                }
                true
            }

            else -> false
        }
    }

    fun stopShowIfRunning() {
        if (slideshow) callbacks.onAnyKey()
    }

    fun pan(dx: Float, dy: Float) {
        callbacks.pan(dx, dy, viewportWidth, viewportHeight, imageWidth, imageHeight)
    }

    return when (event.key) {
        Key.DirectionLeft -> {
            if (zoomed && !slideshow) {
                // Translation is the viewport's offset over the content: a
                // positive offset means the content's left edge is showing.
                // Left then pages to the previous item.
                if (ZoomRules.atRightEdge(state.zoom, viewportWidth, imageWidth)) {
                    callbacks.previous()
                } else {
                    pan(panStepX, 0f)
                }
            } else {
                callbacks.previous()
            }
            true
        }

        Key.DirectionRight -> {
            if (zoomed && !slideshow) {
                // A negative offset means the content's right edge is showing.
                // Right then pages to the next item.
                if (ZoomRules.atLeftEdge(state.zoom, viewportWidth, imageWidth)) {
                    callbacks.next()
                } else {
                    pan(-panStepX, 0f)
                }
            } else {
                callbacks.next()
            }
            true
        }

        Key.DirectionUp -> {
            stopShowIfRunning()
            if (state.zoom.scale <= 1f) callbacks.toggleZoom() else pan(0f, panStepY)
            true
        }

        Key.DirectionDown -> {
            stopShowIfRunning()
            if (state.zoom.scale > 1f) pan(0f, -panStepY)
            true
        }

        Key.DirectionCenter, Key.Enter -> {
            if (!initial) {
                true
            } else if (slideshow) {
                // Stopping reveals the chrome; toggling as well would hide it
                // again immediately.
                callbacks.onAnyKey()
                true
            } else if (zoomed) {
                callbacks.toggleZoom()
                true
            } else {
                callbacks.toggleChrome()
                true
            }
        }

        Key.Pound -> {
            if (initial) {
                stopShowIfRunning()
                callbacks.onSearch()
            }
            true
        }

        Key.Call -> {
            if (initial) callbacks.toggleSlideshow()
            true
        }

        // Star opens the viewer actions; a running show stops first.
        Key.Multiply -> {
            if (initial) {
                stopShowIfRunning()
                onActions()
            }
            true
        }

        else -> false
    }
}
