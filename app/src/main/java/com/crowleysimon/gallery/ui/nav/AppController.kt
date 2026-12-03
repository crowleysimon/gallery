package com.crowleysimon.gallery.ui.nav

enum class HardwareKey { Call, Star, Pound }

/**
 * Hardware-key routing. Screens install an owner-keyed override while they are
 * composed, so a departing screen cannot clear the incoming screen's handler.
 * With no override a key is deliberately inert: global shortcuts only do
 * something the visible screen has implemented.
 */
class AppController(private val navigator: Navigator) {
    var hardwareShortcutsEnabled: Boolean = true

    private var keyOverrideOwner: Any? = null
    private var keyOverride: ((HardwareKey) -> Boolean)? = null

    fun setKeyOverride(owner: Any, handler: (HardwareKey) -> Boolean) {
        keyOverrideOwner = owner
        keyOverride = handler
    }

    fun clearKeyOverride(owner: Any) {
        if (keyOverrideOwner === owner) {
            keyOverrideOwner = null
            keyOverride = null
        }
    }

    /** Returns true only when a visible screen consumed the key. */
    fun handleKey(key: HardwareKey): Boolean {
        if (!hardwareShortcutsEnabled) return false
        return keyOverride?.invoke(key) == true
    }

    /** Visible for tests that need to prove the old owner no longer receives keys. */
    internal fun overrideOwner(): Any? = keyOverrideOwner

    internal fun navigate(): Navigator = navigator
}
