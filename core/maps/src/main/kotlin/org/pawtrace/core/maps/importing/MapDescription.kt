package org.pawtrace.core.maps.importing

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceKind

/** What the metadata of a file says, as far as it helps to draw it. All of it is optional. */
@Serializable
internal class MapDescription(
    val name: String? = null,
    /** It can have HTML. */
    val attribution: String? = null,
    /** How the images of an elevation map keep the heights. */
    val encoding: String? = null,
    @Suppress("ConstructorParameterNaming") private val vector_layers: List<Layer> = emptyList(),
) {
    @Serializable
    class Layer(
        val id: String = "",
        val fields: Map<String, JsonElement> = emptyMap(),
    )

    /** What it is, or an error if the app has no way to draw it. */
    fun kind(type: TileType): AppResult<MapSourceKind> =
        when (type) {
            TileType.MVT -> if (isProtomaps()) AppResult.Ok(MapSourceKind.VECTOR) else UNSUPPORTED
            in IMAGES if encoding == null -> AppResult.Ok(MapSourceKind.RASTER)
            in IMAGES if encoding == TERRARIUM -> AppResult.Ok(MapSourceKind.ELEVATION)
            else -> UNSUPPORTED
        }

    fun styleFamily(kind: MapSourceKind): String? = MapLook.PROTOMAPS_V4.takeIf { kind == MapSourceKind.VECTOR }

    /** The version before had the same layers, but other names for what is in them. */
    private fun isProtomaps() = LAYERS.all { id -> vector_layers.any { it.id == id && "kind" in it.fields } }

    companion object {
        private val UNSUPPORTED = AppResult.Err(AppError.MapFileUnsupported)
        private val IMAGES = setOf(TileType.PNG, TileType.JPEG, TileType.WEBP)
        private const val TERRARIUM = "terrarium"
        private val LAYERS = listOf("earth", "landuse", "roads", "places", "water")
        private val json =
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
            }

        /** A file without a readable description can still be a good map. */
        fun parse(metadata: String): MapDescription =
            try {
                json.decodeFromString<MapDescription>(metadata)
            } catch (_: SerializationException) {
                MapDescription()
            }
    }
}
