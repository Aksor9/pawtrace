package org.pawtrace.app

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/**
 * The system draws its icons over the app. They have to be as light or dark as what the app writes there,
 * because the theme of the app may not be that of the system.
 */
@Composable
internal fun SystemBars(
    statusBarInk: Color,
    navigationBarInk: Color,
) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    DisposableEffect(activity, statusBarInk, navigationBarInk) {
        activity.enableEdgeToEdge(statusBarInk.barStyle(), navigationBarInk.barStyle())
        onDispose {}
    }
}

private fun Color.barStyle(): SystemBarStyle {
    val background = Color.Transparent.toArgb()
    return if (luminance() > MIDDLE) SystemBarStyle.dark(background) else SystemBarStyle.light(background, background)
}

private const val MIDDLE = 0.5f
