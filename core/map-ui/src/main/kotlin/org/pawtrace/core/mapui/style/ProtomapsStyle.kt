package org.pawtrace.core.mapui.style

import org.pawtrace.core.designsystem.theme.MapPalette

/** How to draw a family of vector tiles (SDD §12.6). */
internal interface VectorStyle {
    /** What covers the ground, and the lines on it. */
    fun ground(source: String): List<Layer>

    /** Names and places, which go over the ground and the relief of every map. */
    fun labels(source: String): List<Layer>
}

/**
 * For the [tiles of Protomaps](https://docs.protomaps.com/basemaps/layers), version 4. It is a map for the
 * mountains: paths, water, shelters and names of places come before roads and shops.
 */
internal class ProtomapsStyle(
    palette: MapPalette,
    labels: MapLabels,
) : VectorStyle {
    private val ground = ProtomapsGround(palette)
    private val names = ProtomapsNames(palette.labels, labels)

    override fun ground(source: String): List<Layer> = ground.layers(SourceLayers(source))

    override fun labels(source: String): List<Layer> = names.layers(SourceLayers(source))

    companion object {
        const val FAMILY = "protomaps-v4"
    }
}

internal val IS_AREA: Expression = listOf("==", listOf("geometry-type"), "Polygon")
internal val IS_POINT: Expression = listOf("==", listOf("geometry-type"), "Point")
