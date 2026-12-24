package org.pawtrace.core.designsystem.theme

import androidx.compose.ui.graphics.toArgb
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.model.ColorArgb

/**
 * Colours that the app proposes for a new animal. They stand out on the light and on the dark themes, and
 * neighbours in the list are easy to tell apart. The user can choose any other.
 */
val SubjectPalette: List<ColorArgb> =
    listOf(
        ColorArgb(0xFFC8553D),
        ColorArgb(0xFF4A7BB5),
        ColorArgb(0xFFA8721A),
        ColorArgb(0xFF8A63B8),
        ColorArgb(0xFF2E8B62),
        ColorArgb(0xFFC0458A),
        ColorArgb(0xFF2A8C99),
        ColorArgb(0xFF8C6A54),
    )

/** String resources to call each colour of [SubjectPalette], in the same order, for those who do not see it. */
val SubjectPaletteNames: List<Int> =
    listOf(
        R.string.color_red,
        R.string.color_blue,
        R.string.color_ochre,
        R.string.color_purple,
        R.string.color_green,
        R.string.color_pink,
        R.string.color_teal,
        R.string.color_brown,
    )

/**
 * Whether the colour of an animal can be seen over the map and over the lists (RF-ANI-06). The night theme
 * does not count, because it shows all of them in red.
 */
val SubjectColorCheck: ColorCheck =
    ColorCheck(
        listOf(Palette.Light, Palette.Dark, Palette.HighContrast)
            .flatMap { listOf(it.background, it.surface) }
            .map { ColorArgb(it.toArgb().toLong() and OPAQUE_WHITE) }
            .toSet(),
    )

private const val OPAQUE_WHITE = 0xFFFFFFFF
