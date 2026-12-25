package org.pawtrace.core.mapui.style

import org.pawtrace.core.mapui.MapColors
import org.pawtrace.core.mapui.marker.MapImage

/** What the user has drawn, and the nodes that no animal wears. The animals go over all of it. */
internal class PlaceLayers(
    private val colors: MapColors,
    fontScale: Float,
) {
    private val ageSize = AGE_SIZE * fontScale

    /** Dashed, to tell them from the paths and the tracks without colours. */
    fun zones(): List<Layer> {
        val color = colors.accent.css()
        val round = mapOf("line-join" to "round")
        return listOf(
            layer("zones-area", "fill", MapSources.ZONES, mapOf("fill-color" to color, "fill-opacity" to AREA_OPACITY)),
            layer(
                "zones-casing",
                "line",
                MapSources.ZONES,
                mapOf(
                    "line-color" to colors.background.css(),
                    "line-opacity" to CASING_OPACITY,
                    "line-width" to CASING_WIDTH,
                ),
                round,
            ),
            layer(
                "zones-edge",
                "line",
                MapSources.ZONES,
                mapOf("line-color" to color, "line-width" to EDGE_WIDTH, "line-dasharray" to DASHES),
                round,
            ),
        )
    }

    fun points(): List<Layer> =
        listOf(
            corners(),
            name("zones-names", MapSources.ZONES, "bottom", offset = -ZONE_NAME_GAP),
            nodes(),
            name("nodes-names", MapSources.NODES, "top", NODE_TEXT_TOP + ageSize * LINE_HEIGHT + NAME_GAP),
            layer(
                "places",
                "symbol",
                MapSources.PLACES,
                layout = mapOf("icon-image" to get("image"), "icon-allow-overlap" to true),
            ),
            name("places-names", MapSources.PLACES, "top", PLACE_TEXT_TOP),
        )

    private fun corners() =
        layer(
            "zones-corners",
            "circle",
            MapSources.ZONES,
            mapOf(
                "circle-color" to colors.accent.css(),
                "circle-radius" to CORNER_RADIUS,
                "circle-stroke-color" to colors.background.css(),
                "circle-stroke-width" to 2,
            ),
        ) + ("filter" to has("corner"))

    /** The age is always there, as that of the animals (P3). */
    private fun nodes() =
        layer(
            "nodes",
            "symbol",
            MapSources.NODES,
            halo(colors.muted, colors),
            mapOf(
                "icon-image" to MapImage.OfNode.id,
                "icon-allow-overlap" to true,
                "text-allow-overlap" to true,
                "text-field" to get("age"),
                "text-font" to listOf(MapFonts.NAME),
                "text-size" to ageSize,
                "text-anchor" to "top",
                "text-offset" to listOf(0, NODE_TEXT_TOP / ageSize),
                "text-max-width" to MAX_LETTERS,
                "text-padding" to 0,
                "text-line-height" to LINE_HEIGHT,
            ),
        )

    /** Names hide each other if there is no room for all. */
    private fun name(
        id: String,
        source: String,
        anchor: String,
        offset: Float,
    ) = layer(
        id,
        "symbol",
        source,
        layout =
            mapOf(
                "icon-image" to get("name"),
                "icon-anchor" to anchor,
                "icon-offset" to listOf(0, offset),
                "icon-padding" to 0,
            ),
    ) + ("filter" to has("name"))

    private fun layer(
        id: String,
        type: String,
        source: String,
        paint: Map<String, Any> = emptyMap(),
        layout: Map<String, Any> = emptyMap(),
    ): Layer = mapOf("id" to id, "type" to type, "source" to source, "paint" to paint, "layout" to layout)

    private companion object {
        const val AREA_OPACITY = 0.1
        const val CASING_OPACITY = 0.7
        const val CASING_WIDTH = 5
        const val EDGE_WIDTH = 2.5

        /** As many times the width of the line. */
        val DASHES = listOf(3, 1.5)
        const val CORNER_RADIUS = 7

        const val AGE_SIZE = 12
        const val MAX_LETTERS = 20
        const val LINE_HEIGHT = 1.25f
        const val NAME_GAP = 3f
        const val ZONE_NAME_GAP = 4f

        /** Where the texts start under each picture, from its centre. */
        const val NODE_TEXT_TOP = 14f
        const val PLACE_TEXT_TOP = 19f
    }
}
