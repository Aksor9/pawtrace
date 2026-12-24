package org.pawtrace.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WCAG 2.2 contrast of every pair of colours that the components use (RNF-A11Y-03). */
class PaletteTest {
    private val palettes =
        mapOf(
            "light" to Palette.Light,
            "dark" to Palette.Dark,
            "high contrast" to Palette.HighContrast,
            "night" to Palette.Night,
        )

    @Test
    fun `every text can be read in every theme`() =
        palettes.forEach { (name, palette) ->
            val minimum = if (palette == Palette.HighContrast) ENHANCED else TEXT
            palette.texts().forEach { (pair, colors) -> assertContrast(minimum, "$name: $pair", colors) }
        }

    @Test
    fun `the outline of a control can be told from what surrounds it`() =
        palettes.forEach { (name, palette) ->
            assertContrast(GRAPHIC, "$name: outline on surface", palette.outline to palette.surface)
            assertContrast(GRAPHIC, "$name: outline on background", palette.outline to palette.background)
        }

    /** The relief changes the colour of the ground, but the halo is always under the letters. */
    @Test
    fun `the names and the paths of the map can be told from the ground`() =
        palettes.forEach { (name, palette) ->
            val minimum = if (palette == Palette.HighContrast) ENHANCED else TEXT
            with(palette.map) {
                val inks = listOf(labels.ink, labels.muted, labels.water)
                inks.forEach { assertContrast(minimum, "$name: $it over its halo", it to labels.halo) }
                ground.all().forEach { back ->
                    assertContrast(GRAPHIC, "$name: path over $back", lines.path to back)
                    assertContrast(GRAPHIC, "$name: name over $back", labels.ink to back)
                }
            }
        }

    @Test
    fun `the night theme has nothing but dim red`() {
        // Material adds roles in new versions, and their defaults are not red.
        val roles =
            ColorScheme::class.java.methods
                .filter { it.name.startsWith("get") && it.returnType == Long::class.java && it.parameterCount == 0 }
                .associate { it.name to Color((it.invoke(Palette.Night.toColorScheme()) as Long).toULong()) }
        assertTrue(roles.size > MATERIAL_ROLES, "Only ${roles.size} roles were found")
        roles.forEach { (role, color) ->
            assertTrue(color.isDimRed(), "$role is $color")
        }
        val status = with(Palette.Night.status) { listOf(live, delayed, stale, lost, action, onAction) }
        assertTrue(status.all { it.isDimRed() })
        val map = Palette.Night.map
        val lines = with(map.lines) { listOf(stream, road, mainRoad, edge, track, path, cliff, border, park) }
        val labels = with(map.labels) { listOf(ink, muted, water, halo) }
        val relief = with(map.relief) { listOf(shade, light) }
        (map.ground.all() + lines + labels + relief).forEach { assertTrue(it.isDimRed(), "$it") }
    }

    private fun MapPalette.Ground.all() = listOf(land, forest, scrub, grass, rock, ice, wetland, town, water)

    /** Red is what spoils night vision the least, as long as it carries almost no green or blue. */
    private fun Color.isDimRed(): Boolean =
        green <= OTHER_CHANNELS && blue <= OTHER_CHANNELS && luminance() <= RED_LUMINANCE

    private fun Palette.texts(): Map<String, Pair<Color, Color>> {
        val surfaces = mapOf("background" to background, "surface" to surface, "container" to container)
        val inks =
            mapOf(
                "ink" to ink,
                "muted" to muted,
                "primary" to primary,
                "live" to status.live,
                "delayed" to status.delayed,
                "stale" to status.stale,
                "lost" to status.lost,
            )
        val onSurfaces =
            surfaces.flatMap { (surface, back) ->
                inks.map { (ink, front) -> "$ink on $surface" to (front to back) }
            }
        return onSurfaces.toMap() +
            mapOf(
                "ink on high container" to (ink to containerHigh),
                "on primary" to (onPrimary to primary),
                "on primary container" to (onPrimaryContainer to primaryContainer),
                "on action" to (status.onAction to status.action),
            )
    }

    @Test
    fun `the colours for new animals stand out`() {
        listOf(
            Palette.Light,
            Palette.Dark,
            Palette.HighContrast,
        ).flatMap { listOf(it.background, it.surface) }.forEach {
            SubjectPalette.forEach { color -> assertContrast(GRAPHIC, "$color", Color(color.value) to it) }
        }
        assertEquals(SubjectPalette.distinct(), SubjectPalette)
        assertTrue(SubjectPalette.all(SubjectColorCheck::isVisible))
        assertEquals(SubjectPalette.size, SubjectPaletteNames.distinct().size)
    }

    private fun assertContrast(
        minimum: Float,
        name: String,
        colors: Pair<Color, Color>,
    ) {
        val (one, other) = colors.first.luminance() to colors.second.luminance()
        val contrast = (max(one, other) + FLARE) / (min(one, other) + FLARE)
        assertTrue(contrast >= minimum, "$name has a contrast of $contrast, below $minimum")
    }

    private companion object {
        const val TEXT = 4.5f
        const val ENHANCED = 7f
        const val GRAPHIC = 3f
        const val FLARE = 0.05f
        const val MATERIAL_ROLES = 40
        const val OTHER_CHANNELS = 0.17f

        /** That of pure red. */
        const val RED_LUMINANCE = 0.2126f
    }
}
