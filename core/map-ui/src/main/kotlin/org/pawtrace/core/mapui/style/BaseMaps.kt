package org.pawtrace.core.mapui.style

import org.pawtrace.core.designsystem.theme.MapPalette
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion

/**
 * The maps of the phone, under everything else (SDD §12.6). Each one is a source, and all of them follow the same
 * order: the ground of the vector maps, the relief, their names and, over all that, the maps that are images,
 * which already have their own names and relief.
 *
 * @param regions with a file. The last ones cover the first ones.
 */
internal class BaseMaps(
    private val regions: List<OfflineRegion>,
    private val palette: MapPalette,
    labels: MapLabels,
) {
    private val families: Map<String, VectorStyle> = mapOf(MapLook.PROTOMAPS_V4 to ProtomapsStyle(palette, labels))

    fun sources(): Map<String, Any> =
        regions.associate { region ->
            val type =
                when (region.look.kind) {
                    MapSourceKind.VECTOR -> mapOf("type" to "vector")

                    MapSourceKind.RASTER -> mapOf("type" to "raster", "tileSize" to IMAGE_TILE_PX)

                    // Only the JSON can say how the heights are written in the images.
                    MapSourceKind.ELEVATION -> mapOf("type" to "raster-dem", "encoding" to "terrarium")
                }
            region.source to type + ("url" to "pmtiles://file://${region.filePath}")
        }

    fun layers(): List<Layer> {
        val vectors = of(MapSourceKind.VECTOR).mapNotNull { region -> styleOf(region)?.let { region.source to it } }
        return vectors.flatMap { (source, style) -> style.ground(source) } +
            of(MapSourceKind.ELEVATION).map(::relief) +
            vectors.flatMap { (source, style) -> style.labels(source) } +
            of(MapSourceKind.RASTER).map(::image)
    }

    private fun of(kind: MapSourceKind) = regions.filter { it.look.kind == kind }

    private fun styleOf(region: OfflineRegion) = families[region.look.styleFamily]

    private fun relief(region: OfflineRegion): Layer =
        mapOf(
            "id" to "${region.source}-relief",
            "type" to "hillshade",
            "source" to region.source,
            "paint" to
                mapOf(
                    "hillshade-shadow-color" to palette.relief.shade.css(),
                    "hillshade-accent-color" to palette.relief.shade.css(),
                    "hillshade-highlight-color" to palette.relief.light.css(),
                    "hillshade-exaggeration" to palette.relief.strength,
                    // The light does not turn with the map, or the valleys would look like ridges.
                    "hillshade-illumination-anchor" to "viewport",
                ),
        )

    private fun image(region: OfflineRegion): Layer =
        mapOf(
            "id" to "${region.source}-image",
            "type" to "raster",
            "source" to region.source,
            "paint" to mapOf("raster-brightness-max" to palette.imageBrightness, "raster-fade-duration" to 0),
        )

    private val OfflineRegion.source get() = "map-${id.value}"

    private companion object {
        const val IMAGE_TILE_PX = 256
    }
}
