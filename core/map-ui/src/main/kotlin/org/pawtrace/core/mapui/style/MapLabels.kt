package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import org.pawtrace.core.designsystem.theme.MapPalette

/**
 * How the user reads.
 *
 * @property language of the app, for the names of the maps.
 * @property fontScale how much larger the letters are (RNF-A11Y-03).
 */
internal data class Reading(
    val language: String = "en",
    val fontScale: Float = 1f,
)

/** The names of the base map. A place without a name in the language of the app has the one that people use there. */
internal class MapLabels(
    private val palette: MapPalette.Labels,
    private val reading: Reading,
) {
    private val fontScale = reading.fontScale

    /** The source splits a name that mixes alphabets in up to three. */
    fun name(): Expression =
        firstOf(
            get("name:${reading.language}"),
            listOf("concat", firstOf(get("name"), ""), nextLine("name2"), nextLine("name3")),
        )

    private fun nextLine(name: String): Expression = listOf("case", has(name), listOf("concat", "\n", get(name)), "")

    fun along(
        text: Expression,
        size: Int,
        color: Color,
    ) = SourceLayers.Look(
        halo(color),
        letters(text, size * fontScale) + mapOf("symbol-placement" to "line", "symbol-spacing" to LINE_SPACING_DP),
    )

    fun point(
        text: Expression,
        size: Int,
        color: Color,
    ) = SourceLayers.Look(halo(color), letters(text, size * fontScale) + IMPORTANT_FIRST)

    /** Something with a picture. Its name gives way when there is no room. */
    fun place() =
        SourceLayers.Look(
            halo(palette.ink),
            letters(withHeight(), PLACE_SP * fontScale) + IMPORTANT_FIRST +
                mapOf(
                    "icon-image" to choose("kind", PlaceIcon.entries.map { it.kinds to it.id }, ""),
                    "icon-padding" to 0,
                    "text-anchor" to "top",
                    "text-offset" to listOf(0, PLACE_GAP),
                    "text-optional" to true,
                ),
        )

    private fun withHeight(): Expression =
        listOf("concat", name(), listOf("case", has("elevation"), listOf("concat", "\n", get("elevation"), " m"), ""))

    fun town(): SourceLayers.Look {
        fun size(
            large: Float,
            small: Float,
        ) = listOf("step", firstOf(get("population_rank"), 0), small * fontScale, TOWN_RANK, large * fontScale)
        return SourceLayers.Look(
            halo(palette.ink),
            letters(name(), byZoom(5 to size(large = 13f, small = 11f), 14 to size(large = 20f, small = 15f))) +
                ("symbol-sort-key" to listOf("-", 0, firstOf(get("population_rank"), 0))),
        )
    }

    private fun letters(
        text: Expression,
        size: Any,
    ) = mapOf(
        "text-field" to text,
        "text-font" to listOf(MapFonts.NAME),
        "text-size" to size,
        "text-max-width" to MAX_WIDTH_EM,
    )

    private fun halo(color: Color): Map<String, Any> =
        mapOf(
            "text-color" to color.css(),
            "text-halo-color" to palette.halo.css(),
            "text-halo-width" to HALO_DP,
        )

    private companion object {
        /** The source says from which zoom on each thing deserves a place. */
        val IMPORTANT_FIRST = "symbol-sort-key" to firstOf(get("min_zoom"), 0)
        const val LINE_SPACING_DP = 300
        const val MAX_WIDTH_EM = 9
        const val HALO_DP = 1.5
        const val PLACE_SP = 12
        const val PLACE_GAP = 0.8

        /** From some 20,000 inhabitants on. */
        const val TOWN_RANK = 7
    }
}
