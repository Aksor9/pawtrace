package org.pawtrace.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * The colours of one theme, by what they are for. PaletteTest checks their contrast.
 *
 * @property ink main text.
 * @property muted secondary text.
 * @property container surfaces that stand out from [surface], such as chips.
 */
internal data class Palette(
    val background: Color,
    val surface: Color,
    val container: Color,
    val containerHigh: Color,
    val ink: Color,
    val muted: Color,
    val outline: Color,
    val outlineSoft: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val status: StatusColors,
) {
    companion object {
        /** Forest green over the white of a topographic map. */
        val Light =
            Palette(
                background = Color(0xFFF5F7F4),
                surface = Color(0xFFFFFFFF),
                container = Color(0xFFE6ECE6),
                containerHigh = Color(0xFFDCE4DD),
                ink = Color(0xFF16211B),
                muted = Color(0xFF4A574F),
                outline = Color(0xFF74827A),
                outlineSoft = Color(0xFFC6D0C8),
                primary = Color(0xFF1F5A41),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFCFE8DA),
                onPrimaryContainer = Color(0xFF0B3424),
                status =
                    StatusColors(
                        live = Color(0xFF1B6E45),
                        delayed = Color(0xFF8A5200),
                        stale = Color(0xFF55605A),
                        lost = Color(0xFFB3201B),
                        action = Color(0xFFB84300),
                        onAction = Color(0xFFFFFFFF),
                    ),
            )

        val Dark =
            Palette(
                background = Color(0xFF0E1512),
                surface = Color(0xFF151E1A),
                container = Color(0xFF22302A),
                containerHigh = Color(0xFF2C3B34),
                ink = Color(0xFFE4EBE6),
                muted = Color(0xFFB2BFB7),
                outline = Color(0xFF84928A),
                outlineSoft = Color(0xFF3A4942),
                primary = Color(0xFF8ED3B0),
                onPrimary = Color(0xFF04301F),
                primaryContainer = Color(0xFF1F4D3A),
                onPrimaryContainer = Color(0xFFCFE8DA),
                status =
                    StatusColors(
                        live = Color(0xFF7FD6A4),
                        delayed = Color(0xFFF2B45C),
                        stale = Color(0xFFA9B5AE),
                        lost = Color(0xFFFF9D94),
                        action = Color(0xFFFFB38A),
                        onAction = Color(0xFF4A1A00),
                    ),
            )

        /** For direct sunlight: at least 7:1 in every text. */
        val HighContrast =
            Palette(
                background = Color(0xFFFFFFFF),
                surface = Color(0xFFFFFFFF),
                container = Color(0xFFEDEDED),
                containerHigh = Color(0xFFE2E2E2),
                ink = Color(0xFF000000),
                muted = Color(0xFF262626),
                outline = Color(0xFF000000),
                outlineSoft = Color(0xFF000000),
                primary = Color(0xFF003D27),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFFD7F2E3),
                onPrimaryContainer = Color(0xFF00281A),
                status =
                    StatusColors(
                        live = Color(0xFF004D2C),
                        delayed = Color(0xFF5C3300),
                        stale = Color(0xFF333333),
                        lost = Color(0xFF8A0008),
                        action = Color(0xFF7A2B00),
                        onAction = Color(0xFFFFFFFF),
                    ),
            )

        /**
         * Only dim red, which does not spoil the eyes' adaptation to the dark. States can not have a
         * colour of their own here: their shape and text tell them apart.
         */
        val Night =
            Palette(
                background = Color(0xFF000000),
                surface = Color(0xFF0A0000),
                container = Color(0xFF180200),
                containerHigh = Color(0xFF200300),
                ink = Color(0xFFF02814),
                muted = Color(0xFFEE2612),
                outline = Color(0xFFBE1A0C),
                outlineSoft = Color(0xFF5A0C05),
                primary = Color(0xFFF02814),
                onPrimary = Color(0xFF000000),
                primaryContainer = Color(0xFF260400),
                onPrimaryContainer = Color(0xFFF02814),
                status =
                    StatusColors(
                        live = Color(0xFFF02814),
                        delayed = Color(0xFFF02814),
                        stale = Color(0xFFEE2612),
                        lost = Color(0xFFF02814),
                        action = Color(0xFFF02814),
                        onAction = Color(0xFF000000),
                    ),
            )
    }
}
