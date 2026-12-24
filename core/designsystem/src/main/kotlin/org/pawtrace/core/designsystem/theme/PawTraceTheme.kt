package org.pawtrace.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.pawtrace.core.domain.settings.ThemeMode

private val LocalStatusColors = staticCompositionLocalOf { Palette.Light.status }
private val LocalMapPalette = staticCompositionLocalOf { Palette.Light.map }
private val LocalBorders = staticCompositionLocalOf { Borders() }
private val LocalIsNight = staticCompositionLocalOf { false }

/** Theme of the app (RF-CFG-03). */
@Composable
fun PawTraceTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val palette =
        when (mode) {
            ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) Palette.Dark else Palette.Light
            ThemeMode.LIGHT -> Palette.Light
            ThemeMode.DARK -> Palette.Dark
            ThemeMode.HIGH_CONTRAST -> Palette.HighContrast
            ThemeMode.NIGHT -> Palette.Night
        }
    CompositionLocalProvider(
        LocalStatusColors provides palette.status,
        LocalMapPalette provides palette.map,
        LocalBorders provides if (mode == ThemeMode.HIGH_CONTRAST) ThickBorders else Borders(),
        LocalIsNight provides (mode == ThemeMode.NIGHT),
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = PawTraceTypography,
            content = content,
        )
    }
}

/** What the theme adds to that of Material. */
object PawTraceTheme {
    val status: StatusColors
        @Composable @ReadOnlyComposable
        get() = LocalStatusColors.current

    val map: MapPalette
        @Composable @ReadOnlyComposable
        get() = LocalMapPalette.current

    val borders: Borders
        @Composable @ReadOnlyComposable
        get() = LocalBorders.current

    /** The colour that the user gave to an animal, except at night, when only red can be used. */
    @Composable
    @ReadOnlyComposable
    fun subjectColor(color: Color): Color = if (LocalIsNight.current) MaterialTheme.colorScheme.primary else color

    /** What can be read over the colour of an animal, which can be any. */
    val subjectInks: SubjectInks
        @Composable @ReadOnlyComposable
        get() = SubjectInks(light = if (LocalIsNight.current) MaterialTheme.colorScheme.primary else Color.White)
}

/** For letters and icons over the colour of an animal. */
@Immutable
data class SubjectInks(
    val light: Color,
    val dark: Color = Color.Black,
) {
    fun over(background: Color): Color = if (background.luminance() > READABLE_WITH_BLACK) dark else light

    private companion object {
        /** Above this luminance, black has more contrast than white. */
        const val READABLE_WITH_BLACK = 0.179f
    }
}

private val ThickBorders = Borders(normal = 2.dp, surface = 2.dp)

/** Every role is set, so that no colour of the default theme of Material appears anywhere. */
internal fun Palette.toColorScheme(): ColorScheme =
    lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = primaryContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = onPrimaryContainer,
        tertiary = status.action,
        onTertiary = status.onAction,
        tertiaryContainer = container,
        onTertiaryContainer = ink,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = container,
        onSurfaceVariant = muted,
        surfaceTint = surface,
        inverseSurface = ink,
        inverseOnSurface = surface,
        error = status.lost,
        onError = surface,
        errorContainer = container,
        onErrorContainer = status.lost,
        outline = outline,
        outlineVariant = outlineSoft,
        scrim = Color.Black,
        surfaceBright = surface,
        surfaceDim = background,
        surfaceContainer = container,
        surfaceContainerHigh = containerHigh,
        surfaceContainerHighest = containerHigh,
        surfaceContainerLow = background,
        surfaceContainerLowest = surface,
        primaryFixed = primaryContainer,
        primaryFixedDim = primaryContainer,
        onPrimaryFixed = onPrimaryContainer,
        onPrimaryFixedVariant = onPrimaryContainer,
        secondaryFixed = primaryContainer,
        secondaryFixedDim = primaryContainer,
        onSecondaryFixed = onPrimaryContainer,
        onSecondaryFixedVariant = onPrimaryContainer,
        tertiaryFixed = container,
        tertiaryFixedDim = container,
        onTertiaryFixed = ink,
        onTertiaryFixedVariant = ink,
    )
