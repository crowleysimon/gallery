package com.crowleysimon.gallery

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.AccessStateStore
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.MediaSharer
import com.crowleysimon.gallery.data.MessageStore
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.HintBarStyle
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.ui.GalleryRoot
import com.crowleysimon.gallery.ui.emptyActionsScreen
import com.crowleysimon.gallery.ui.components.MessageHost
import com.crowleysimon.gallery.ui.components.ProvideHintBarStyle
import com.crowleysimon.gallery.ui.nav.ActionsSource
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.HardwareKey
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.NavigatorSaver
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.screens.albums.AlbumsRoute
import com.crowleysimon.gallery.ui.screens.favorites.FavoritesRoute
import com.crowleysimon.gallery.ui.screens.photos.PhotosRoute
import com.crowleysimon.gallery.ui.theme.GalleryTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** True only when Android accepted the sender; false is a launch failure, not denial. */
internal fun runDeleteConsentLaunch(launch: () -> Unit): Boolean = try {
    launch()
    true
} catch (_: Exception) {
    false
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var settings: SettingsStore

    @Inject
    lateinit var accessStore: AccessStateStore

    @Inject
    lateinit var deleteCoordinator: DeleteCoordinator

    @Inject
    lateinit var messageStore: MessageStore

    private var controller: AppController? = null
    private var permissionAsked by mutableStateOf(false)
    private var pendingExternalScreen by mutableStateOf<Screen.Viewer?>(null)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshAccess()
    }

    private val deleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        deleteCoordinator.onConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                deleteCoordinator.requests.collect { request ->
                    val launched = runDeleteConsentLaunch {
                        deleteLauncher.launch(
                            androidx.activity.result.IntentSenderRequest.Builder(request.sender)
                                .build(),
                        )
                    }
                    if (!launched) {
                        // A provider can reject the sender at launch time; the
                        // originating screen still needs its honest failure.
                        deleteCoordinator.onLaunchFailure()
                    }
                }
            }
        }
        val initialExternal = if (savedInstanceState == null) {
            parseExternalViewIntent(intent, contentResolver)
        } else {
            null
        }
        setContent {
            val asked by settings.permissionAsked.collectAsStateWithLifecycle(initialValue = false)
            val access by accessStore.state.collectAsStateWithLifecycle()
            val hintBarStyle: HintBarStyle? by settings.hintBarStyle
                .collectAsStateWithLifecycle(initialValue = null)
            val navigator = rememberSaveable(saver = NavigatorSaver) {
                if (initialExternal != null) {
                    Navigator(listOf(initialExternal))
                } else {
                    Navigator()
                }
            }
            val appController = remember(navigator) { AppController(navigator) }
            SideEffect { controller = appController }
            LaunchedEffect(pendingExternalScreen) {
                val screen = pendingExternalScreen ?: return@LaunchedEffect
                val current = navigator.current
                if (current is Screen.Viewer && current.source.isExternal) {
                    navigator.replaceTop(screen)
                } else {
                    navigator.push(screen)
                }
                pendingExternalScreen = null
            }
            LaunchedEffect(asked) {
                permissionAsked = asked
                refreshAccess()
            }
            ProvideHintBarStyle(style = hintBarStyle) {
                GalleryTheme {
                    MessageHost(messageStore) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            GalleryRoot(
                                navigator = navigator,
                                controller = appController,
                                access = access,
                                permissionAsked = permissionAsked,
                                onRequestAccess = ::requestAccess,
                                onOpenSettings = ::openAppSettings,
                                onExit = ::finish,
                                onShare = { uris -> MediaSharer.share(this, uris) },
                                onDelete = deleteCoordinator::request,
                                photosContent = {
                                    PhotosRoute(
                                        onActivate = { item ->
                                            navigator.push(
                                                Screen.Viewer(item.uri, ViewerSource.photos()),
                                            )
                                        },
                                        onCall = { item ->
                                            navigator.push(viewerForGridCall(item))
                                        },
                                        onTabSelected = { tab ->
                                            navigator.replaceTop(Screen.Root(tab))
                                        },
                                        onSelectMore = ::requestAccess,
                                        onExit = ::finish,
                                        onActions = { item ->
                                            navigator.push(
                                                Screen.Actions(
                                                    ActionsSource(
                                                        uris = listOf(item.uri),
                                                        viewerSource = ViewerSource.photos(),
                                                    ),
                                                ),
                                            )
                                        },
                                        onShare = { uris -> MediaSharer.share(this, uris) },
                                        onDelete = deleteCoordinator::request,
                                        onSearch = { navigator.push(Screen.Search) },
                                        onEmptyActions = {
                                            navigator.push(
                                                emptyActionsScreen(ViewerSource.photos()),
                                            )
                                        },
                                        controller = appController,
                                    )
                                },
                                albumsContent = {
                                    AlbumsRoute(
                                        onOpenAlbum = { bucket ->
                                            navigator.push(
                                                Screen.Album(bucket.id, bucket.name),
                                            )
                                        },
                                        onSlideshow = { bucket ->
                                            navigator.push(
                                                Screen.Viewer(
                                                    uri = "",
                                                    source = ViewerSource.album(bucket.id),
                                                    startSlideshow = true,
                                                ),
                                            )
                                        },
                                        onTabSelected = { tab ->
                                            navigator.replaceTop(Screen.Root(tab))
                                        },
                                        onSelectMore = ::requestAccess,
                                        onExit = ::finish,
                                        onSearch = { navigator.push(Screen.Search) },
                                        onEmptyActions = {
                                            navigator.push(
                                                emptyActionsScreen(ViewerSource.photos()),
                                            )
                                        },
                                        controller = appController,
                                    )
                                },
                                favoritesContent = {
                                    FavoritesRoute(
                                        onActivate = { item ->
                                            navigator.push(
                                                Screen.Viewer(item.uri, ViewerSource.favorites()),
                                            )
                                        },
                                        onCall = { item ->
                                            navigator.push(
                                                viewerForGridCall(item, ViewerSource.favorites()),
                                            )
                                        },
                                        onTabSelected = { tab ->
                                            navigator.replaceTop(Screen.Root(tab))
                                        },
                                        onSelectMore = ::requestAccess,
                                        onExit = ::finish,
                                        onActions = { item ->
                                            navigator.push(
                                                Screen.Actions(
                                                    ActionsSource(
                                                        uris = listOf(item.uri),
                                                        allowSelect = false,
                                                        viewerSource = ViewerSource.favorites(),
                                                        allowSortFilter = false,
                                                    ),
                                                ),
                                            )
                                        },
                                        onSearch = { navigator.push(Screen.Search) },
                                        onEmptyActions = {
                                            navigator.push(
                                                emptyActionsScreen(
                                                    viewerSource = ViewerSource.favorites(),
                                                    allowSortFilter = false,
                                                ),
                                            )
                                        },
                                        controller = appController,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseExternalViewIntent(intent, contentResolver)?.let { screen ->
            pendingExternalScreen = screen
        }
    }

    override fun onResume() {
        super.onResume()
        // A grant can change in system settings while the app is in the
        // background, so re-read the live permission state every time.
        refreshAccess()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val ctl = controller
        if (ctl != null && event.repeatCount == 0 && ctl.hardwareShortcutsEnabled) {
            when (keyCode) {
                KeyEvent.KEYCODE_CALL -> {
                    if (ctl.handleKey(HardwareKey.Call)) return true
                }

                KeyEvent.KEYCODE_STAR -> {
                    if (ctl.handleKey(HardwareKey.Star)) return true
                }

                KeyEvent.KEYCODE_POUND -> {
                    if (ctl.handleKey(HardwareKey.Pound)) return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun requestAccess() {
        // Record the request before the system dialog appears, so a denial is
        // remembered as "denied" rather than re-onboarded on every launch.
        permissionAsked = true
        lifecycleScope.launch {
            settings.setPermissionAsked(true)
            permissionLauncher.launch(AccessChecker.permissions)
        }
    }

    private fun refreshAccess() {
        accessStore.update(AccessChecker.state(this, permissionAsked))
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No settings app on this build; the permission screen still
            // explains how to grant access.
        }
    }
}

/**
 * Grid Call is Play: a video opens and starts immediately; a photo opens with
 * the slideshow already running. Extracted so the wiring is testable without
 * standing up the whole activity.
 */
internal fun viewerForGridCall(
    item: MediaItem,
    source: ViewerSource = ViewerSource.photos(),
): Screen.Viewer =
    if (item.type == MediaType.VIDEO) {
        Screen.Viewer(item.uri, source, autoplayVideo = true)
    } else {
        Screen.Viewer(item.uri, source, startSlideshow = true)
    }
