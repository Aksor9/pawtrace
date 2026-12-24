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
    val map: MapPalette,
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
                map =
                    MapPalette(
                        ground =
                            MapPalette.Ground(
                                land = Color(0xFFF5F7F4),
                                forest = Color(0xFFD3E7CB),
                                scrub = Color(0xFFE3EDD3),
                                grass = Color(0xFFECF3DE),
                                rock = Color(0xFFE8E5DF),
                                ice = Color(0xFFE0F1F8),
                                wetland = Color(0xFFD8EAE4),
                                town = Color(0xFFEAE6E2),
                                water = Color(0xFFABD4EB),
                            ),
                        lines =
                            MapPalette.Lines(
                                stream = Color(0xFF4A8FBC),
                                road = Color(0xFFFFFFFF),
                                mainRoad = Color(0xFFF9D98C),
                                edge = Color(0xFF9C9186),
                                track = Color(0xFF84602F),
                                path = Color(0xFFA63D12),
                                cliff = Color(0xFF8A8178),
                                border = Color(0xFF7E4F9C),
                                park = Color(0xFF3F8250),
                            ),
                        labels =
                            MapPalette.Labels(
                                ink = Color(0xFF16211B),
                                muted = Color(0xFF45524A),
                                water = Color(0xFF175480),
                                halo = Color(0xFFF8FAF7),
                            ),
                        relief =
                            MapPalette.Relief(
                                shade = Color(0x73473C2C),
                                light = Color(0x99FFFFFF),
                                strength = 0.4f,
                            ),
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
                map =
                    MapPalette(
                        ground =
                            MapPalette.Ground(
                                land = Color(0xFF121A16),
                                forest = Color(0xFF16291C),
                                scrub = Color(0xFF18231A),
                                grass = Color(0xFF1A241B),
                                rock = Color(0xFF222625),
                                ice = Color(0xFF243740),
                                wetland = Color(0xFF152A2B),
                                town = Color(0xFF202826),
                                water = Color(0xFF11303F),
                            ),
                        lines =
                            MapPalette.Lines(
                                stream = Color(0xFF4D93B8),
                                road = Color(0xFF63706A),
                                mainRoad = Color(0xFFA78B52),
                                edge = Color(0xFF0A0F0D),
                                track = Color(0xFFB5976C),
                                path = Color(0xFFE08F5E),
                                cliff = Color(0xFF78827D),
                                border = Color(0xFFB792D1),
                                park = Color(0xFF5B9E69),
                            ),
                        labels =
                            MapPalette.Labels(
                                ink = Color(0xFFE4EBE6),
                                muted = Color(0xFFB2BFB7),
                                water = Color(0xFF9CD0EA),
                                halo = Color(0xFF0E1512),
                            ),
                        relief =
                            MapPalette.Relief(
                                shade = Color(0xB3000000),
                                light = Color(0x26DCEBE2),
                                strength = 0.45f,
                            ),
                        imageBrightness = 0.6f,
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
                map =
                    MapPalette(
                        ground =
                            MapPalette.Ground(
                                land = Color(0xFFFFFFFF),
                                forest = Color(0xFFDDF1D5),
                                scrub = Color(0xFFEDF5E3),
                                grass = Color(0xFFF5FAEC),
                                rock = Color(0xFFF0F0F0),
                                ice = Color(0xFFE6F6FD),
                                wetland = Color(0xFFE0F1EC),
                                town = Color(0xFFEFEFEF),
                                water = Color(0xFFA6D8F5),
                            ),
                        lines =
                            MapPalette.Lines(
                                stream = Color(0xFF00508C),
                                road = Color(0xFFFFFFFF),
                                mainRoad = Color(0xFFFFCE3D),
                                edge = Color(0xFF000000),
                                track = Color(0xFF5C3900),
                                path = Color(0xFF9C1F00),
                                cliff = Color(0xFF4A4A4A),
                                border = Color(0xFF5B0080),
                                park = Color(0xFF00591F),
                            ),
                        labels =
                            MapPalette.Labels(
                                ink = Color(0xFF000000),
                                muted = Color(0xFF262626),
                                water = Color(0xFF003A68),
                                halo = Color(0xFFFFFFFF),
                            ),
                        relief =
                            MapPalette.Relief(
                                shade = Color(0x66000000),
                                light = Color(0x00FFFFFF),
                                strength = 0.35f,
                            ),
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
                map =
                    MapPalette(
                        ground =
                            MapPalette.Ground(
                                land = Color(0xFF000000),
                                forest = Color(0xFF0A0100),
                                scrub = Color(0xFF070000),
                                grass = Color(0xFF050000),
                                rock = Color(0xFF0E0200),
                                ice = Color(0xFF140300),
                                wetland = Color(0xFF0A0100),
                                town = Color(0xFF100200),
                                water = Color(0xFF1A0300),
                            ),
                        lines =
                            MapPalette.Lines(
                                stream = Color(0xFF7A1409),
                                road = Color(0xFF5C0F07),
                                mainRoad = Color(0xFF8E170B),
                                edge = Color(0xFF000000),
                                track = Color(0xFF9E1A0D),
                                path = Color(0xFFD9230F),
                                cliff = Color(0xFF5C0F07),
                                border = Color(0xFF8E170B),
                                park = Color(0xFF6A1108),
                            ),
                        labels =
                            MapPalette.Labels(
                                ink = Color(0xFFF02814),
                                muted = Color(0xFFEE2612),
                                water = Color(0xFFEE2612),
                                halo = Color(0xFF000000),
                            ),
                        relief =
                            MapPalette.Relief(
                                shade = Color(0xCC000000),
                                light = Color(0x26F02814),
                                strength = 0.4f,
                            ),
                        imageBrightness = 0.3f,
                    ),
            )
    }
}
