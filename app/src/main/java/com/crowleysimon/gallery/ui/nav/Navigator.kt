package com.crowleysimon.gallery.ui.nav

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList

class Navigator(initialStack: List<Screen> = listOf(Screen.Root(RootTab.PHOTOS))) {
    private val stack: SnapshotStateList<Screen> = mutableStateListOf<Screen>().apply {
        addAll(initialStack.ifEmpty { listOf(Screen.Root(RootTab.PHOTOS)) })
    }

    /** Called for every route removed from the stack so its saveable state can be evicted. */
    var onScreenRemoved: ((Screen) -> Unit)? = null

    val current: Screen get() = stack.last()
    val previous: Screen? get() = stack.getOrNull(stack.lastIndex - 1)
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) {
        if (stack.last() == screen) return
        stack.add(screen)
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        val removed = stack.removeAt(stack.lastIndex)
        onScreenRemoved?.invoke(removed)
        return true
    }

    fun replaceTop(screen: Screen) {
        val removed = stack[stack.lastIndex]
        stack[stack.lastIndex] = screen
        if (removed != screen) onScreenRemoved?.invoke(removed)
    }

    fun popToRoot() {
        while (stack.size > 1) {
            val removed = stack.removeAt(stack.lastIndex)
            onScreenRemoved?.invoke(removed)
        }
    }

    /** The stack as its members' [Screen.saveKey]s, oldest first; [NavigatorSaver] round-trips it. */
    fun saveKeys(): List<String> = stack.map { it.saveKey() }
}

/**
 * Family §2: the stack survives process death. Each [Screen] is saved as its
 * stable [Screen.saveKey] and rebuilt through [screenForKey], so a user whose
 * process is killed comes back to the screen they were on — not a reset root.
 * The same keys [com.crowleysimon.gallery.ui.GalleryRoot] uses to scope
 * per-screen saveable state, which is what lets an unsaved editor draft restore
 * too. A saved stack whose base is not a [Screen.Root] (an old or partial save)
 * is repaired with the default root so Back always has somewhere to land.
 */
val NavigatorSaver: Saver<Navigator, List<String>> = Saver(
    save = { it.saveKeys() },
    restore = { keys ->
        val screens = keys.mapNotNull(::screenForKey)
        val stack = if (
            screens.firstOrNull() is Screen.Root ||
            (screens.firstOrNull() as? Screen.Viewer)?.source?.isExternal == true
        ) {
            screens
        } else {
            listOf(Screen.Root(RootTab.PHOTOS)) + screens
        }
        Navigator(stack)
    },
)
