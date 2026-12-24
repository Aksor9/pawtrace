package org.pawtrace.app

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat

/**
 * The system draws its icons over the app. They have to be as light or dark as what the app writes there,
 * because the theme of the app may not be that of the system.
 *
 * `ComponentActivity.enableEdgeToEdge` is not for this: when something changes in the phone, it goes back to the
 * colours of the first time that it was called.
 */
@Composable
internal fun SystemBars(
    statusBarInk: Color,
    navigationBarInk: Color,
) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, statusBarInk, navigationBarInk) {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = statusBarInk.isDark()
            isAppearanceLightNavigationBars = navigationBarInk.isDark()
        }
        onDispose {}
    }
}

private fun Color.isDark(): Boolean = luminance() <= MIDDLE

private const val MIDDLE = 0.5f
