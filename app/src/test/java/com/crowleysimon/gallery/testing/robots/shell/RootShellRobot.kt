package com.crowleysimon.gallery.testing.robots.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.testing.robots.ScreenRobot
import com.crowleysimon.gallery.testing.robots.ScreenTestHarness
import com.crowleysimon.gallery.ui.GalleryRoot
import com.crowleysimon.gallery.ui.nav.AppController
import com.crowleysimon.gallery.ui.nav.Navigator
import com.crowleysimon.gallery.ui.nav.RootTab
import com.crowleysimon.gallery.ui.nav.Screen
import com.crowleysimon.gallery.ui.theme.GalleryTheme

/** Root slot routing and tab replacement, not state eviction logic. */
class RootShellRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    private lateinit var navigator: Navigator

    fun showRoot(initial: RootTab): Navigator {
        navigator = Navigator(listOf(Screen.Root(initial)))
        val controller = AppController(navigator)
        setContent {
            GalleryTheme {
                GalleryRoot(
                    navigator = navigator,
                    controller = controller,
                    access = AccessState.Full,
                    permissionAsked = true,
                    onRequestAccess = {},
                    onOpenSettings = {},
                    onExit = {},
                    onShare = {},
                    onDelete = {},
                    photosContent = { Stub("photos-content") },
                    albumsContent = { Stub("albums-content") },
                    favoritesContent = { Stub("favorites-content") },
                )
            }
        }
        return navigator
    }

    fun selectTab(tab: RootTab) {
        runOnIdle { navigator.replaceTop(Screen.Root(tab)) }
    }

    fun assertContentDisplayed(tag: String) = assertTagDisplayed(tag)
    fun assertContentAbsent(tag: String) = assertTagAbsent(tag)

    @Composable
    private fun Stub(tag: String) {
        Box(modifier = Modifier.fillMaxSize().testTag(tag))
    }
}

/** The real saveable holder and counter probes used by the eviction test. */
class SaveableRootStateRobot(harness: ScreenTestHarness) : ScreenRobot<ScreenTestHarness>(harness) {
    lateinit var holder: SaveableStateHolder
        private set

    private var showRoot by mutableStateOf(true)
    private var showDetails by mutableStateOf(true)

    fun render() {
        setContent {
            holder = rememberSaveableStateHolder()
            GalleryTheme {
                Column {
                    if (showRoot) {
                        holder.SaveableStateProvider(Screen.Root(RootTab.PHOTOS).saveKey()) {
                            CounterProbe("root-state")
                        }
                    }
                    if (showDetails) {
                        holder.SaveableStateProvider(
                            Screen.Details("content://media/external/images/media/1").saveKey(),
                        ) {
                            CounterProbe("details-state")
                        }
                    }
                }
            }
        }
    }

    fun click(tag: String) = clickTag(tag)

    fun assertValue(tag: String, expected: Int) = assertTagText(tag, expected.toString())

    fun hideBoth() {
        showRoot = false
        showDetails = false
        waitForIdle()
    }

    fun restoreBoth() {
        showRoot = true
        showDetails = true
        waitForIdle()
    }

    @Composable
    private fun CounterProbe(tag: String) {
        var value by rememberSaveable { mutableIntStateOf(0) }
        Button(
            onClick = { value++ },
            modifier = Modifier.testTag(tag),
        ) {
            Text(text = value.toString())
        }
    }
}
