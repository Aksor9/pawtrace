package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.mapui.MapColors
import org.pawtrace.core.mapui.marker.MapImage
import org.pawtrace.core.mapui.marker.MarkerPainter
import org.pawtrace.core.model.OfflineRegion
import java.util.Locale
import kotlin.math.roundToInt

/** Sources whose data the map writes after loading the style. */
internal object MapSources {
    const val GRID = "grid"
    const val UNCERTAINTY = "uncertainty"
    const val TRACKS = "tracks"
    const val SUBJECTS = "subjects"

    /** Apart from the others, so that it never disappears in a group. */
    const val SELECTED = "selected"
    const val USER = "user"
    const val ZONES = "zones"
    const val PLACES = "places"
    const val NODES = "nodes"

    /** Those that are just shapes. That of the animals has more to say. */
    val Plain = listOf(GRID, UNCERTAINTY, TRACKS, SELECTED, USER, ZONES, PLACES, NODES)
}

/** Layers that answer to a touch. */
internal object MapLayers {
    const val GROUPS = "groups"
    val Markers = listOf(MapSources.SUBJECTS, MapSources.SELECTED).map(::markersOf)
    val Rings = listOf(MapSources.SUBJECTS, MapSources.SELECTED).map(::ringsOf)

    fun markersOf(source: String) = "$source-markers"

    fun ringsOf(source: String) = "$source-rings"
}

/**
 * Writes the MapLibre style (SDD §12.6). Everything that it refers to is in the phone, so that it works without
 * coverage.
 */
internal object StyleComposer {
    /**
     * @param regions the maps under everything else. Where there is none, there is a grid.
     */
    fun compose(
        colors: MapColors,
        regions: List<OfflineRegion> = emptyList(),
        reading: Reading = Reading(),
        fonts: MapFonts = MapFonts(),
    ): String {
        val maps = BaseMaps(regions, colors.map, MapLabels(colors.map.labels, reading))
        val places = PlaceLayers(colors, reading.fontScale)
        val layers =
            listOf(background(colors)) + grid(colors) + maps.layers() + places.zones() + uncertainty() +
                tracks(colors) + places.points() + user() + Subjects(colors, reading.fontScale).layers()
        return json(
            mapOf(
                "version" to STYLE_VERSION,
                "name" to "PawTrace",
                "glyphs" to MapFonts.GLYPHS,
                "font-faces" to fonts.faces(),
                "sources" to maps.sources() + sources(),
                "layers" to layers,
            ),
        ).toString()
    }

    private fun sources() =
        MapSources.Plain.associateWith { emptySource() } + (MapSources.SUBJECTS to emptySource() + grouping())

    private fun emptySource(): Map<String, Any> =
        mapOf("type" to "geojson", "data" to mapOf("type" to "FeatureCollection", "features" to emptyList<Any>()))

    /** Markers that would cover each other become one with a counter (SDD §14.3). */
    private fun grouping(): Map<String, Any> =
        mapOf(
            "cluster" to true,
            "clusterRadius" to GROUP_RADIUS_DP,
            "maxzoom" to MAX_ZOOM + 1,
            "clusterMaxZoom" to MAX_ZOOM,
            "clusterProperties" to mapOf("severity" to listOf("max", listOf("get", "severity"))),
        )

    private fun background(colors: MapColors) =
        mapOf(
            "id" to "background",
            "type" to "background",
            "paint" to mapOf("background-color" to colors.background.css()),
        )

    /** A reference for distances where there is no base map (RF-MAP-12). */
    private fun grid(colors: MapColors) =
        listOf(
            mapOf(
                "id" to "grid-lines",
                "type" to "line",
                "source" to MapSources.GRID,
                "paint" to
                    mapOf(
                        "line-color" to colors.grid.css(),
                        "line-width" to listOf("case", listOf("get", "main"), 1.4, 0.8),
                        "line-opacity" to listOf("case", listOf("get", "main"), 0.6, 0.35),
                    ),
            ),
            mapOf(
                "id" to "grid-labels",
                "type" to "symbol",
                "source" to MapSources.GRID,
                "filter" to listOf("has", "label"),
                "layout" to
                    mapOf(
                        "symbol-placement" to "line",
                        "symbol-spacing" to 320,
                        "text-field" to listOf("get", "label"),
                        "text-font" to listOf(MapFonts.NAME),
                        "text-size" to 11,
                    ),
                "paint" to halo(colors.muted, colors),
            ),
        )

    /** How far the true position can be (RF-MAP-05). */
    private fun uncertainty() =
        listOf(
            mapOf(
                "id" to "uncertainty-area",
                "type" to "fill",
                "source" to MapSources.UNCERTAINTY,
                "paint" to mapOf("fill-color" to listOf("get", "color"), "fill-opacity" to 0.12),
            ),
            mapOf(
                "id" to "uncertainty-edge",
                "type" to "line",
                "source" to MapSources.UNCERTAINTY,
                "paint" to
                    mapOf("line-color" to listOf("get", "color"), "line-opacity" to 0.6, "line-width" to 1.5),
            ),
        )

    /** Over a wider line of the background, because the colour of an animal can be like that of the map. */
    private fun tracks(colors: MapColors) =
        listOf(
            "tracks-casing" to
                mapOf("line-color" to colors.background.css(), "line-opacity" to 0.8, "line-width" to 6),
            "tracks-line" to
                mapOf("line-color" to listOf("get", "color"), "line-width" to 3),
        ).map { (id, paint) ->
            mapOf(
                "id" to id,
                "type" to "line",
                "source" to MapSources.TRACKS,
                "layout" to mapOf("line-cap" to "round", "line-join" to "round"),
                "paint" to paint,
            )
        }

    private fun user() =
        listOf(
            mapOf(
                "id" to "user",
                "type" to "symbol",
                "source" to MapSources.USER,
                "layout" to
                    mapOf(
                        "icon-image" to listOf("get", "image"),
                        "icon-rotate" to listOf("get", "heading"),
                        "icon-rotation-alignment" to "map",
                        "icon-allow-overlap" to true,
                        "icon-ignore-placement" to true,
                    ),
            ),
        )

    /** The names go below the markers, so that the names are what hides if there is no room for everything. */
    private class Subjects(
        private val colors: MapColors,
        private val fontScale: Float,
    ) {
        private val ageSize = 12 * fontScale

        fun layers(): List<Map<String, Any>> {
            val sources = listOf(MapSources.SUBJECTS, MapSources.SELECTED)
            return sources.map(::rings) + sources.map(::names) + groups() + sources.map(::markers)
        }

        /** The map makes it grow and fade over and over: something is wrong here (SDD §11.2). */
        private fun rings(source: String): Map<String, Any> =
            mapOf(
                "id" to MapLayers.ringsOf(source),
                "type" to "circle",
                "source" to source,
                "filter" to listOf("==", listOf("get", "severity"), Freshness.LOST.severity),
                "paint" to
                    mapOf(
                        "circle-color" to colors.alert.css(),
                        "circle-opacity" to 0,
                        "circle-radius" to 28,
                        "circle-stroke-color" to colors.alert.css(),
                        "circle-stroke-width" to 3,
                    ),
            )

        private fun names(source: String): Map<String, Any> =
            mapOf(
                "id" to "$source-names",
                "type" to "symbol",
                "source" to source,
                "filter" to listOf("has", "name"),
                "layout" to
                    mapOf(
                        "icon-image" to listOf("get", "name"),
                        "icon-anchor" to "top",
                        "icon-offset" to listOf(0, MarkerPainter.TEXT_TOP_DP + ageSize * LINE_HEIGHT + NAME_GAP_DP),
                        "icon-padding" to 0,
                        "symbol-sort-key" to listOf("-", 0, listOf("get", "severity")),
                    ),
            )

        private fun groups(): Map<String, Any> =
            mapOf(
                "id" to MapLayers.GROUPS,
                "type" to "symbol",
                "source" to MapSources.SUBJECTS,
                "filter" to listOf("has", "point_count"),
                "layout" to
                    onTop() +
                    mapOf(
                        "icon-image" to groupImage(),
                        "text-field" to listOf("get", "point_count_abbreviated"),
                        "text-font" to listOf(MapFonts.NAME),
                        "text-size" to 15,
                    ),
                "paint" to mapOf("text-color" to colors.background.css()),
            )

        private fun groupImage(): List<Any> {
            val cases = Freshness.entries.flatMap { listOf(it.severity, MapImage.OfGroup(it).id) }
            return listOf("match", listOf("get", "severity")) + cases + MapImage.OfGroup(Freshness.LIVE).id
        }

        /** The age is always there, whatever it covers (P3). */
        private fun markers(source: String): Map<String, Any> {
            val isOld = listOf(">=", listOf("get", "severity"), Freshness.STALE.severity)
            return mapOf(
                "id" to MapLayers.markersOf(source),
                "type" to "symbol",
                "source" to source,
                "filter" to listOf("has", "image"),
                "layout" to
                    onTop() +
                    mapOf(
                        "icon-image" to listOf("get", "image"),
                        "symbol-sort-key" to listOf("get", "severity"),
                        "text-field" to listOf("get", "age"),
                        "text-font" to listOf(MapFonts.NAME),
                        "text-size" to ageSize,
                        "text-anchor" to "top",
                        "text-offset" to listOf(0, MarkerPainter.TEXT_TOP_DP / ageSize),
                        "text-max-width" to 20,
                        "text-padding" to 0,
                        "text-line-height" to LINE_HEIGHT,
                    ),
                "paint" to
                    halo(colors.ink, colors) +
                    ("text-color" to listOf("case", isOld, colors.alert.css(), colors.ink.css())),
            )
        }

        private fun onTop() = mapOf("icon-allow-overlap" to true, "text-allow-overlap" to true)
    }

    /** Closer than this, the error of the GPS is larger than the screen. */
    const val MAX_ZOOM = 20
    private const val GROUP_RADIUS_DP = 44
    private const val LINE_HEIGHT = 1.25f

    /** MapLibre hides a name that only touches the age above it. */
    private const val NAME_GAP_DP = 3
    private const val STYLE_VERSION = 8
}

/** Letters that can be read over anything. */
internal fun halo(
    text: Color,
    colors: MapColors,
): Map<String, Any> =
    mapOf(
        "text-color" to text.css(),
        "text-halo-color" to colors.background.css(),
        "text-halo-width" to 2,
    )

/** The order in which states need attention: a group shows that of the worst one. */
internal val Freshness.severity: Int
    get() =
        when (this) {
            // It is not on the map.
            Freshness.NO_DATA -> -1

            Freshness.LIVE -> 0

            Freshness.DELAYED -> 1

            Freshness.STALE -> 2

            Freshness.LOST -> 3
        }

internal fun Color.css(): String {
    val rgb = String.format(Locale.ROOT, "#%06X", toArgb() and RGB_MASK)
    if (alpha == 1f) return rgb
    val channels = listOf(red, green, blue).joinToString { (it * CHANNEL_MAX).roundToInt().toString() }
    return "rgba($channels, ${String.format(Locale.ROOT, "%.2f", alpha)})"
}

private const val RGB_MASK = 0xFFFFFF
private const val CHANNEL_MAX = 255
