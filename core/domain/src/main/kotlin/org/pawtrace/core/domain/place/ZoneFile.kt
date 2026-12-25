package org.pawtrace.core.domain.place

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.UserMarker

/** A zone that comes in a file. */
public data class ZoneInFile(
    /** `null` if the file does not say it. */
    public val name: String?,
    public val shape: Geofence.Shape,
)

/** The zones as GeoJSON, which other programs also read and write. */
public object ZoneFile {
    /**
     * The zones and the markers. GeoJSON has no circles, so a round zone is a point that says its radius in
     * metres.
     */
    public fun write(
        zones: List<Geofence>,
        markers: List<UserMarker>,
    ): String {
        val features = zones.map(::featureOf) + markers.map(::featureOf)
        return features.joinToString(",\n", """{"type":"FeatureCollection","features":[""" + "\n", "\n]}\n")
    }

    private fun featureOf(zone: Geofence): JsonObject =
        feature(GeoJson.geometryOf(zone.shape)) {
            put("name", zone.name)
            put("kind", "zone")
            (zone.shape as? Geofence.Shape.Circle)?.let { put(RADIUS, it.radiusM) }
        }

    private fun featureOf(marker: UserMarker): JsonObject =
        feature(GeoJson.point(marker.position)) {
            put("name", marker.name)
            put("kind", "marker")
            put("icon", marker.iconKey)
        }

    private fun feature(
        geometry: JsonObject,
        properties: JsonObjectBuilder.() -> Unit,
    ) = buildJsonObject {
        put("type", "Feature")
        put("properties", buildJsonObject(properties))
        put("geometry", geometry)
    }

    /**
     * All the areas of a file, in its order. An area of several parts gives one zone for each. A point is an area
     * only if it says its radius, as [write] does, and a line never is. Fails with [AppError.ZoneFileUnreadable]
     * if there is no area, or if the app does not understand one of them, because the user would miss it.
     */
    public fun read(text: String): AppResult<List<ZoneInFile>> {
        val zones = GeoJson.parse(text)?.let { areas(it, name = null) }.orEmpty()
        val known = zones.filterNotNull()
        return if (known.isEmpty() || known.size < zones.size) UNREADABLE else AppResult.Ok(known)
    }

    /** `null` for each area that is wrong. */
    private fun areas(
        element: JsonElement?,
        name: String?,
    ): List<ZoneInFile?> {
        val item = element as? JsonObject ?: return emptyList()
        val coordinates = item["coordinates"]
        return when (item.text("type")) {
            "FeatureCollection" -> item.list("features").flatMap { areas(it, name) }
            "Feature" -> circle(item)?.let(::listOf) ?: areas(item["geometry"], nameIn(item["properties"]))
            "GeometryCollection" -> item.list("geometries").flatMap { areas(it, name) }
            "MultiPolygon" -> (coordinates as? JsonArray).orEmpty().map { area(it, name) }
            "Polygon" -> listOf(area(coordinates, name))
            else -> emptyList()
        }
    }

    private fun area(
        coordinates: JsonElement?,
        name: String?,
    ) = GeoJson.polygon(coordinates)?.let { ZoneInFile(name, it) }

    /** `null` if it is something else, or if it is wrong: then it is only a point. */
    private fun circle(feature: JsonObject): ZoneInFile? {
        val properties = feature["properties"] as? JsonObject
        val radiusM = (properties?.get(RADIUS) as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 && it.isFinite() }
        val point = (feature["geometry"] as? JsonObject)?.takeIf { it.text("type") == "Point" }
        val shape = if (radiusM == null || point == null) null else GeoJson.shapeOf(point, radiusM)
        return shape?.let { ZoneInFile(nameIn(properties), it) }
    }

    /** Each program writes the name in its own way. */
    private fun nameIn(properties: JsonElement?): String? {
        val texts = (properties as? JsonObject).orEmpty().mapKeys { it.key.lowercase() }
        return nameKeys.firstNotNullOfOrNull { key ->
            (texts[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.list(key: String) = (this[key] as? JsonArray).orEmpty()

    private const val RADIUS = "radiusM"
    private val nameKeys = listOf("name", "title", "nombre")
    private val UNREADABLE = AppResult.Err(AppError.ZoneFileUnreadable)
}
