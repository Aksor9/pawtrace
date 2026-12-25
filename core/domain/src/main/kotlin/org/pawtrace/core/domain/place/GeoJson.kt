package org.pawtrace.core.domain.place

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7

/** Shapes as GeoJSON (RFC 7946), which is what the maps of a computer write. */
public object GeoJson {
    /** Only its geometry. A circle is its centre, because GeoJSON has no circles: its radius goes apart. */
    public fun write(shape: Geofence.Shape): String = geometryOf(shape).toString()

    internal fun geometryOf(shape: Geofence.Shape): JsonObject =
        when (shape) {
            is Geofence.Shape.Circle -> point(shape.center)
            is Geofence.Shape.Polygon -> geometry("Polygon", JsonArray((listOf(shape.outer) + shape.holes).map(::ring)))
        }

    internal fun point(position: LatLonE7): JsonObject = geometry("Point", numbers(position))

    /** Two or more. */
    internal fun line(positions: List<LatLonE7>): JsonObject =
        geometry("LineString", JsonArray(positions.map(::numbers)))

    /**
     * What [write] wrote.
     *
     * @param radiusM of the circle around a point.
     */
    public fun read(
        geometry: String,
        radiusM: Double? = null,
    ): Geofence.Shape? = parse(geometry)?.let { shapeOf(it, radiusM) }

    internal fun shapeOf(
        geometry: JsonObject,
        radiusM: Double?,
    ): Geofence.Shape? {
        val coordinates = geometry["coordinates"]
        return if (radiusM == null) {
            polygon(coordinates)
        } else {
            position(coordinates)?.let { Geofence.Shape.Circle(it, radiusM) }
        }
    }

    internal fun parse(text: String): JsonObject? =
        try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: SerializationException) {
            null
        }

    internal fun polygon(coordinates: JsonElement?): Geofence.Shape.Polygon? {
        val rings = (coordinates as? JsonArray)?.map(::corners).orEmpty()
        val known = rings.filterNotNull()
        return if (known.isEmpty() || known.size < rings.size) {
            null
        } else {
            Geofence.Shape.Polygon(known.first(), known.drop(1))
        }
    }

    /** GeoJSON repeats the first corner at the end, and the app does not. */
    private fun corners(ring: JsonElement): List<LatLonE7>? {
        val points = (ring as? JsonArray)?.map(::position).orEmpty()
        val known = points.filterNotNull()
        val open = if (known.size > 1 && known.first() == known.last()) known.dropLast(1) else known
        return open.takeIf { known.size == points.size && it.distinct().size >= Geofence.Shape.Polygon.MIN_CORNERS }
    }

    /** The longitude goes first, and there can be the altitude too. */
    private fun position(coordinates: JsonElement?): LatLonE7? {
        val numbers = (coordinates as? JsonArray)?.map { (it as? JsonPrimitive)?.doubleOrNull }.orEmpty()
        val longitude = numbers.getOrNull(0)
        val latitude = numbers.getOrNull(1)
        return if (longitude == null || latitude == null) null else LatLonE7.ofDegreesOrNull(latitude, longitude)
    }
}

private fun geometry(
    type: String,
    coordinates: JsonArray,
) = JsonObject(mapOf("type" to JsonPrimitive(type), "coordinates" to coordinates))

private fun ring(corners: List<LatLonE7>) = JsonArray((corners + corners.first()).map(::numbers))

/** GeoJSON writes the longitude first. */
private fun numbers(position: LatLonE7) =
    JsonArray(listOf(JsonPrimitive(position.longitude), JsonPrimitive(position.latitude)))
