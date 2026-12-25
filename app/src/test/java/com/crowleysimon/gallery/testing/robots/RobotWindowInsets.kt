package com.crowleysimon.gallery.testing.robots

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets as OverriddenWindowInsets
import androidx.core.view.WindowInsetsCompat

/** Keeps the existing Gallery inset override's exact composable nesting and API alias. */
@Composable
fun RobotWindowInsetsOverride(
    insets: WindowInsetsCompat,
    content: @Composable () -> Unit,
) = DeviceConfigurationOverride(DeviceConfigurationOverride.OverriddenWindowInsets(insets)) {
    content()
}
