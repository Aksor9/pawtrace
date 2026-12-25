package org.pawtrace.core.mapui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import org.pawtrace.core.designsystem.theme.MapPalette
import org.pawtrace.core.designsystem.theme.PawTraceTheme

/** What the theme of the app gives to the style of the map. */
@Immutable
internal data class MapColors(
    val background: Color,
    val grid: Color,
    val ink: Color,
    val muted: Color,
    /** What the user has drawn. */
    val accent: Color,
    /** For what needs attention. It always comes with a shape or a text. */
    val alert: Color,
    /** For the offline maps. */
    val map: MapPalette,
) {
    companion object {
        val current: MapColors
            @Composable @ReadOnlyComposable
            get() =
                with(MaterialTheme.colorScheme) {
                    MapColors(
                        background = background,
                        grid = outline,
                        ink = onBackground,
                        muted = onSurfaceVariant,
                        accent = primary,
                        alert = PawTraceTheme.status.lost,
                        map = PawTraceTheme.map,
                    )
                }
    }
}
