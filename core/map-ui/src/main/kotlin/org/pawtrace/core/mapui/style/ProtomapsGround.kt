package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import org.pawtrace.core.designsystem.theme.MapPalette
import org.pawtrace.core.mapui.style.SourceLayers.Look.Companion.area
import org.pawtrace.core.mapui.style.SourceLayers.Look.Companion.line

/** The surfaces and the lines of [ProtomapsStyle]. */
internal class ProtomapsGround(
    private val palette: MapPalette,
) {
    fun layers(tiles: SourceLayers): List<Layer> =
        with(tiles) { surfaces() + water() + edges() + ways() + roads() + listOf(borders()) }

    private fun SourceLayers.surfaces(): List<Layer> {
        val colors = palette.ground
        val covers =
            listOf(
                listOf("forest", "wood") to colors.forest.css(),
                listOf("scrub", "orchard", "vineyard") to colors.scrub.css(),
                listOf("grassland", "grass", "meadow", "farmland", "park", "golf_course", "village_green") to
                    colors.grass.css(),
                listOf("bare_rock", "barren", "scree", "sand", "beach", "quarry") to colors.rock.css(),
                listOf("glacier") to colors.ice.css(),
                listOf("wetland") to colors.wetland.css(),
                listOf("urban_area", "residential", "industrial", "commercial", "aerodrome", "school", "hospital") to
                    colors.town.css(),
            )
        val isCover = isOneOf("kind", covers.flatMap { it.first })
        val fill = choose("kind", covers, colors.land.css())
        return listOf(
            layer("land", "fill", "earth", IS_AREA, look = area(colors.land.css())),
            // From afar the source only has a rough drawing of what covers the ground.
            layer("cover", "fill", "landcover", isCover, look = area(fill, byZoom(5 to 1, 8 to 0))),
            layer("ground", "fill", "landuse", isCover, look = area(fill, byZoom(5 to 0, 8 to 1))),
        )
    }

    private fun SourceLayers.water(): List<Layer> {
        val width = choose("kind", listOf(listOf("river") to 5, listOf("canal") to 3), 2)
        return listOf(
            layer("water", "fill", "water", IS_AREA, look = area(palette.ground.water.css())),
            layer(
                "streams",
                "line",
                "water",
                isOneOf("kind", "river", "canal", "stream"),
                minZoom = 8,
                look = line(palette.lines.stream.css(), byZoom(8 to 0.5, 13 to 1.1, 18 to width)),
            ),
        )
    }

    private fun SourceLayers.edges() =
        listOf(
            layer(
                "parks",
                "line",
                "landuse",
                isOneOf("kind", "national_park", "nature_reserve", "protected_area"),
                minZoom = 8,
                look = line(palette.lines.park.css(), byZoom(8 to 0.8, 14 to 2.5), "line-opacity" to 0.45),
            ),
            layer(
                "cliffs",
                "line",
                "earth",
                isOneOf("kind", "cliff"),
                minZoom = 12,
                look = line(palette.lines.cliff.css(), byZoom(12 to 0.6, 16 to 2.5)),
            ),
            layer("buildings", "fill", "buildings", minZoom = 13, look = area(palette.lines.edge.css(), 0.6)),
        )

    /** Those of the animals and of who looks for them. */
    private fun SourceLayers.ways() =
        listOf(
            layer(
                "tracks",
                "line",
                "roads",
                all(isOneOf("kind", "path"), isOneOf("kind_detail", "track")),
                minZoom = 11,
                look = way(palette.lines.track, byZoom(11 to 0.6, 14 to 1.8, 18 to 6), listOf(6, 1.2)),
            ),
            layer(
                "paths",
                "line",
                "roads",
                all(isOneOf("kind", "path"), not(isOneOf("kind_detail", "track", STREET))),
                minZoom = 11,
                look = way(palette.lines.path, byZoom(11 to 0.6, 14 to 1.5, 18 to 4), listOf(2.5, 1.2)),
            ),
            layer(
                "rails",
                "line",
                "roads",
                isOneOf("kind", "rail"),
                minZoom = 9,
                look = way(palette.lines.edge, byZoom(9 to 0.8, 16 to 3), listOf(3, 1)),
            ),
        )

    private fun way(
        color: Color,
        width: Expression,
        dashes: List<Number>,
    ) = line(color.css(), width, "line-dasharray" to dashes, "line-opacity" to FAINT_IF_TUNNEL)

    private fun SourceLayers.roads(): List<Layer> {
        val isRoad =
            listOf("any", isOneOf("kind", "highway", "major_road", "minor_road"), isOneOf("kind_detail", STREET))
        val main = listOf("highway", "major_road") to palette.lines.mainRoad.css()
        val color = choose("kind", listOf(main), palette.lines.road.css())
        val opacity = "line-opacity" to FAINT_IF_TUNNEL
        val rounded = mapOf("line-cap" to "round", "line-join" to "round")
        return listOf(
            layer(
                "road-edges",
                "line",
                "roads",
                isRoad,
                minZoom = 9,
                look = line(palette.lines.edge.css(), roadWidth(edge = 1.5), opacity, layout = rounded),
            ),
            layer(
                "roads",
                "line",
                "roads",
                isRoad,
                minZoom = 5,
                look = line(color, roadWidth(edge = 0.0), opacity, layout = rounded),
            ),
        )
    }

    private fun SourceLayers.borders() =
        layer(
            "borders",
            "line",
            "boundaries",
            listOf("<=", get("kind_detail"), 4),
            look =
                line(
                    palette.lines.border.css(),
                    byZoom(4 to 0.6, 14 to listOf("case", listOf("<=", get("kind_detail"), 2), 2.5, 1.2)),
                    "line-dasharray" to listOf(5, 2, 1, 2),
                    "line-opacity" to 0.7,
                ),
        )

    private fun roadWidth(edge: Double) =
        byZoom(
            5 to 0.4,
            9 to choose("kind", listOf(listOf("highway") to 2 + edge, listOf("major_road") to 1.2 + edge), 0),
            13 to choose("kind", listOf(listOf("highway") to 5 + edge, listOf("major_road") to 3.5 + edge), 1.5 + edge),
            18 to choose("kind", listOf(listOf("highway") to 20 + edge, listOf("major_road") to 16 + edge), 10 + edge),
        )

    private companion object {
        /** A path for the source, and a street for the user. */
        const val STREET = "pedestrian"

        /** What goes under the ground can not be followed by an animal, nor by who looks for it. */
        val FAINT_IF_TUNNEL: Expression = listOf("case", has("is_tunnel"), 0.35, 1)
    }
}
