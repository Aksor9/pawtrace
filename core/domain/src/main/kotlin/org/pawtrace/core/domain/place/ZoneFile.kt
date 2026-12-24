package org.pawtrace.core.domain.place

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Geofence

/** A zone that comes in a file. */
public data class ZoneInFile(
    /** `null` if the file does not say it. */
    public val name: String?,
    public val shape: Geofence.Shape.Polygon,
)

/** The zones that another program wrote as GeoJSON. */
public object ZoneFile {
    /**
     * All the areas of a file, in its order. An area of several parts gives one zone for each. Points and lines
     * are not areas, so they do not count. Fails with [AppError.ZoneFileUnreadable] if there is no area, or if
     * the app does not understand one of them, because the user would miss it.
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
            "Feature" -> areas(item["geometry"], nameIn(item["properties"]))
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

    /** Each program writes the name in its own way. */
    private fun nameIn(properties: JsonElement?): String? {
        val texts = (properties as? JsonObject).orEmpty().mapKeys { it.key.lowercase() }
        return nameKeys.firstNotNullOfOrNull { key ->
            (texts[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.list(key: String) = (this[key] as? JsonArray).orEmpty()

    private val nameKeys = listOf("name", "title", "nombre")
    private val UNREADABLE = AppResult.Err(AppError.ZoneFileUnreadable)
}
