package org.pawtrace.core.domain.map

import kotlinx.serialization.Serializable
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.MapSourcePolicy
import org.pawtrace.core.model.TileFormat
import org.pawtrace.core.model.TileServer

/** What the user has written about a source of maps of their own, complete or not (SDD §12.3). */
@Serializable
public data class MapSourceDraft(
    public val name: String = "",
    /** Of a PMTiles file, or of the tiles of a server if it has `{z}`, `{x}` and `{y}`. */
    public val address: String = "",
    public val chosenKind: MapSourceKind? = null,
    public val chosenFormat: TileFormat? = null,
    public val attribution: String = "",
    /** The most detail that it has, or that its provider allows. */
    public val maxZoom: Int,
    /** The user says that the provider allows it, because nobody else can check it. */
    public val areTermsAccepted: Boolean = false,
) {
    /** It gives its maps tile by tile. */
    public val isTileServer: Boolean
        get() = MapSource.TILE_PLACES.all { it in address }

    /** A tile server of images has no lines nor names that the app can draw in its own way. */
    public val kinds: List<MapSourceKind>
        get() = MapSourceKind.entries.filter { it != MapSourceKind.VECTOR || !isTileServer }

    public val kind: MapSourceKind
        get() = chosenKind?.takeIf { it in kinds } ?: kinds.first()

    /** Many addresses say it. */
    public val format: TileFormat
        get() = chosenFormat ?: TileFormat.entries.find { it.isIn(address) } ?: TileFormat.PNG

    /** What stops it from being saved, or nothing. */
    public val problems: Set<Problem>
        get() =
            buildSet {
                if (name.isBlank()) add(Problem.NO_NAME)
                if (!hasGoodAddress()) add(Problem.WRONG_ADDRESS)
                if (attribution.isBlank()) add(Problem.NO_ATTRIBUTION)
                if (!areTermsAccepted) add(Problem.TERMS_NOT_ACCEPTED)
            }

    public enum class Problem {
        NO_NAME,
        WRONG_ADDRESS,
        NO_ATTRIBUTION,
        TERMS_NOT_ACCEPTED,
    }

    private fun hasGoodAddress(): Boolean {
        val rest = address.trim().removePrefix(HTTPS)
        val host = rest.substringBefore('/')
        // One place alone is a mistake.
        val hasAllPlaces = isTileServer || MapSource.TILE_PLACES.none { it in address }
        return rest != address.trim() && "." in host && host != rest && rest.none(Char::isWhitespace) && hasAllPlaces
    }

    /**
     * The source, or `null` while there are [problems].
     *
     * @param typicalTileBytes of a tile server, to estimate its maps before the download.
     */
    public fun toSource(
        id: MapSourceId,
        typicalTileBytes: Int,
    ): MapSource? {
        if (problems.isNotEmpty()) return null
        return MapSource(
            id = id,
            names = mapOf(ANY_LANGUAGE to name.trim()),
            kind = kind,
            strategy = if (isTileServer) DownloadStrategy.XYZ_TILES else DownloadStrategy.PMTILES_EXTRACT,
            urls = listOf(address.trim()),
            attribution = attribution.trim(),
            license = "",
            policy =
                MapSourcePolicy(
                    offlineAllowed = true,
                    maxZoomOffline = maxZoom,
                    // Only the user knows the terms. The limits of the phone still apply.
                    maxBytesPerRegion = Long.MAX_VALUE,
                    requiresApiKey = MapSource.KEY_PLACE in address,
                    termsUrl = "",
                ),
            styleFamily = MapLook.PROTOMAPS_V4.takeIf { kind == MapSourceKind.VECTOR },
            tiles = if (isTileServer) TileServer(format, mapOf(0 to typicalTileBytes.toLong())) else null,
        )
    }
}

private fun TileFormat.isIn(address: String): Boolean {
    val names = if (this == TileFormat.JPEG) listOf("jpg", "jpeg") else listOf(name.lowercase())
    return names.any { address.contains(it, ignoreCase = true) }
}

private const val HTTPS = "https://"
private const val ANY_LANGUAGE = "en"
