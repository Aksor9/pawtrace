package org.pawtrace.core.mapui.style

import org.pawtrace.core.mapui.MapColors
import org.pawtrace.core.mapui.content.SignalDot.Companion.RING
import org.pawtrace.core.mapui.content.SignalDot.Companion.STRONG_RADIUS
import org.pawtrace.core.mapui.content.SignalDot.Companion.WEAK_RADIUS

/** Where the animals have been. */
internal class TrackLayers(
    private val colors: MapColors,
) {
    /** Over a wider line of the background, because the colour of an animal can be like that of the map. */
    fun all(): List<Layer> =
        listOf(
            line("tracks-casing", colors.background.css(), CASING_WIDTH, "line-opacity" to CASING_OPACITY),
            line("tracks-gaps", get("color"), GAP_WIDTH, "line-dasharray" to DASHES) + ("filter" to has("gap")),
            line("tracks-line", get("color"), WIDTH) + ("filter" to not(has("gap"))),
            dots(),
            names(),
            cursor(),
        )

    private fun line(
        id: String,
        color: Any,
        width: Any,
        vararg paint: Pair<String, Any>,
    ): Layer =
        mapOf(
            "id" to id,
            "type" to "line",
            "source" to MapSources.TRACKS,
            "layout" to mapOf("line-cap" to "round", "line-join" to "round"),
            "paint" to mapOf("line-color" to color, "line-width" to width) + paint,
        )

    /** They repeat along the way, but they do not turn with it. */
    private fun names(): Layer =
        mapOf(
            "id" to "tracks-names",
            "type" to "symbol",
            "source" to MapSources.TRACKS,
            "filter" to has("name"),
            "layout" to
                mapOf(
                    "symbol-placement" to "line",
                    "symbol-spacing" to NAME_SPACING,
                    "icon-image" to get("name"),
                    "icon-rotation-alignment" to "viewport",
                ),
        )

    /** The weak ones go over the others, because they say where the range ends. */
    private fun dots(): Layer =
        mapOf(
            "id" to "dots",
            "type" to "circle",
            "source" to MapSources.DOTS,
            "layout" to mapOf("circle-sort-key" to listOf("-", get("level"))),
            "paint" to
                mapOf(
                    "circle-color" to get("color"),
                    "circle-radius" to
                        listOf(
                            "interpolate",
                            listOf("linear"),
                            get("level"),
                            0,
                            WEAK_RADIUS.value,
                            1,
                            STRONG_RADIUS.value,
                        ),
                    "circle-stroke-color" to colors.background.css(),
                    "circle-stroke-width" to RING.value,
                ),
        )

    private fun cursor(): Layer =
        mapOf(
            "id" to "cursor",
            "type" to "circle",
            "source" to MapSources.CURSOR,
            "paint" to
                mapOf(
                    "circle-color" to get("color"),
                    "circle-radius" to CURSOR_RADIUS,
                    "circle-stroke-color" to colors.background.css(),
                    "circle-stroke-width" to CURSOR_RING,
                ),
        )

    private companion object {
        const val WIDTH = 3
        const val CASING_WIDTH = 6
        const val CASING_OPACITY = 0.8

        /** Round ends make each dash longer than what it says here, in widths of the line. */
        const val GAP_WIDTH = 2
        val DASHES = listOf(1, 3)
        const val NAME_SPACING = 220
        const val CURSOR_RADIUS = 8
        const val CURSOR_RING = 3
    }
}
