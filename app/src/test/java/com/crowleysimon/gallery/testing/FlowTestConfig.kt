package com.crowleysimon.gallery.testing

/**
 * Values the environment rule feeds into Hilt modules that must be decided
 * before `MainActivity` launches.
 *
 * A module cannot read a test instance: Hilt builds the graph while the activity
 * starts, before `hiltRule.inject()` has populated the test's fields. This small
 * holder is the seam between the pre-launch rule and `TestSettingsModule`.
 */
object FlowTestConfig {
    /**
     * Seeded into the real DataStore's `permission_asked` key. A denied start
     * needs this true, otherwise the screen correctly shows the first-run
     * onboarding rather than the "access is turned off" recovery state.
     */
    @Volatile
    var permissionAsked: Boolean = false

    fun reset() {
        permissionAsked = false
    }
}
