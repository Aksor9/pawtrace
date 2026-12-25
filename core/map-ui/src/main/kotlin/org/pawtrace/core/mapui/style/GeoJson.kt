package org.pawtrace.core.mapui.style

import androidx.compose.ui.graphics.Color
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.RouteCursor
import org.pawtrace.core.mapui.content.SignalDot
import org.pawtrace.core.mapui.content.SubjectMarker
import org.pawtrace.core.mapui.content.TrackLine
import org.pawtrace.core.mapui.content.UserMarker
import org.pawtrace.core.mapui.grid.GridLine
import org.pawtrace.core.mapui.marker.MapImage
import org.pawtrace.core.model.LatLonE7

/** Data of the map as GeoJSON, which is how MapLibre receives it. */
internal object GeoJson {
    fun grid(lines: List<GridLine>): String =
        collection(
            lines.map { line ->
                val label = line.label?.let { mapOf("label" to it) }.orEmpty()
                feature("LineString", line.points.map(::coordinates), mapOf("main" to line.isMain) + label)
            },
        )

    fun subjects(markers: List<SubjectMarker>): String =
        collection(
            markers.map {
                val properties =
                    mapOf(
                        "id" to it.id.value,
                        "image" to MapImage.of(it).id,
                        "name" to MapImage.OfName(it.name).id,
                        "age" to it.age,
                        "severity" to it.freshness.severity,
                    )
                feature("Point", coordinates(it.position), properties)
            },
        )

    fun tracks(tracks: List<TrackLine>): String =
        collection(
            tracks.filter { it.points.size > 1 }.map { track ->
                val properties =
                    buildMap {
                        put("color", track.color.css())
                        if (track.isGap) put("gap", true)
                        track.name?.let { put("name", MapImage.OfName(it).id) }
                    }
                feature("LineString", track.points.map(::coordinates), properties)
            },
        )

    fun cursor(cursor: RouteCursor?): String =
        collection(
            listOfNotNull(cursor).map {
                feature("Point", coordinates(it.position), mapOf("color" to it.color.css()))
            },
        )

    fun dots(dots: List<SignalDot>): String =
        collection(
            dots.map {
                feature("Point", coordinates(it.position), mapOf("color" to it.color.css(), "level" to it.level))
            },
        )

    fun user(user: UserMarker?): String {
        val features =
            listOfNotNull(user).map {
                val image = MapImage.OfUser(hasHeading = it.headingDeg != null)
                val properties = mapOf("image" to image.id, "heading" to (it.headingDeg ?: 0.0))
                feature("Point", coordinates(it.position), properties)
            }
        return collection(features)
    }

    /** Circles of the error of each position that has one. */
    fun uncertainty(circles: List<ErrorCircle>): String =
        collection(
            circles.filter { it.radiusM > 0 }.map {
                val points = circle(it.center, it.radiusM)
                val ring = (points + points.first()).map(::coordinates)
                feature("Polygon", listOf(ring), mapOf("color" to it.color.css()))
            },
        )

    fun circle(
        center: LatLonE7,
        radiusM: Double,
    ): List<LatLonE7> = List(CIRCLE_SIDES) { Geodesy.destination(center, FULL_TURN * it / CIRCLE_SIDES, radiusM) }

    fun collection(features: List<Any>): String =
        json(mapOf("type" to "FeatureCollection", "features" to features)).toString()

    fun feature(
        type: String,
        coordinates: List<Any>,
        properties: Map<String, Any>,
    ) = mapOf(
        "type" to "Feature",
        "geometry" to mapOf("type" to type, "coordinates" to coordinates),
        "properties" to properties,
    )

    /** GeoJSON writes the longitude first. */
    fun coordinates(position: LatLonE7) = listOf(position.longitude, position.latitude)

    private const val CIRCLE_SIDES = 48
    private const val FULL_TURN = 360.0
}

internal data class ErrorCircle(
    val center: LatLonE7,
    val radiusM: Double,
    val color: Color,
)
