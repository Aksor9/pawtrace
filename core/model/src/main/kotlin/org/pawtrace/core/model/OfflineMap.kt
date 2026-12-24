package org.pawtrace.core.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant

public enum class MapSourceKind {
    VECTOR,
    RASTER,
    ELEVATION,
}

public enum class DownloadStrategy {
    PMTILES_EXTRACT,
    XYZ_TILES,
    FILE_IMPORT,
}

/** What the provider allows. A source without a policy cannot be downloaded (SDD §12.3). */
public data class MapSourcePolicy(
    public val offlineAllowed: Boolean,
    public val maxZoomOffline: Int,
    public val maxBytesPerRegion: Long,
    public val requiresApiKey: Boolean,
    public val termsUrl: String,
) {
    init {
        require(maxZoomOffline in ZOOMS) { "Zoom out of range" }
        require(maxBytesPerRegion > 0) { "Size must be positive" }
    }
}

/**
 * The date in the address of a map that is published again and again, and kept only for some days (SDD §12.3).
 *
 * @property pattern as in `DateTimeFormatter`.
 */
public data class DatedAddress(
    public val pattern: String,
    public val lookbackDays: Int,
) {
    private val formatter =
        requireNotNull(runCatching { DateTimeFormatter.ofPattern(pattern, Locale.ROOT) }.getOrNull()) { "Bad pattern" }

    init {
        require(lookbackDays in 0..MAX_LOOKBACK_DAYS) { "Too many days" }
    }

    /** From today backwards. */
    public fun from(today: LocalDate): List<String> = (0L..lookbackDays).map { today.minusDays(it).format(formatter) }

    public companion object {
        /** Where the date goes in an address. */
        public const val PLACE: String = "{date}"
        private const val MAX_LOOKBACK_DAYS = 60
    }
}

public enum class TileFormat {
    PNG,
    JPEG,
    WEBP,
}

/** What a server that gives its tiles one by one does not say before the download. */
public data class TileServer(
    public val format: TileFormat,
    /** From each of these zooms on. With them the size of a region is estimated. */
    public val averageBytes: Map<Int, Long>,
) {
    init {
        require(averageBytes.isNotEmpty() && averageBytes.all { (z, bytes) -> z in ZOOMS && bytes > 0 }) {
            "Wrong sizes"
        }
    }
}

/** What the app needs to draw a map. Each region keeps its own, because it outlives the catalogue. */
public data class MapLook(
    public val kind: MapSourceKind,
    /** Whom to thank for the map. It is always on the screen (RF-OFF-08). */
    public val attribution: String,
    /** Which styles can draw it, or `null` if it needs none, like an image. */
    public val styleFamily: String? = null,
) {
    init {
        require(attribution.isNotBlank()) { "Blank attribution" }
    }

    public companion object {
        /** Of the maps with the [layers of Protomaps](https://docs.protomaps.com/basemaps/layers), version 4. */
        public const val PROTOMAPS_V4: String = "protomaps-v4"
    }
}

/** Origin of map data. */
public data class MapSource(
    public val id: MapSourceId,
    /** Name per language tag. */
    public val names: Map<String, String>,
    public val kind: MapSourceKind,
    public val strategy: DownloadStrategy,
    /** In order of preference: if one fails, the next one is tried (REV-18). */
    public val urls: List<String>,
    public val attribution: String,
    public val license: String,
    public val policy: MapSourcePolicy,
    /** If the addresses have a date. */
    public val date: DatedAddress? = null,
    /** See [MapLook.styleFamily]. */
    public val styleFamily: String? = null,
    /** Only with [DownloadStrategy.XYZ_TILES]. */
    public val tiles: TileServer? = null,
) {
    public val look: MapLook = MapLook(kind, attribution, styleFamily)

    /** @param language as in the tag of a locale. */
    public fun nameIn(language: String): String = names[language] ?: names[DEFAULT_LANGUAGE] ?: names.values.first()

    init {
        require(names.isNotEmpty() && names.values.none(String::isBlank)) { "Blank name" }
        require(strategy == DownloadStrategy.FILE_IMPORT || urls.isNotEmpty()) { "A remote source needs a URL" }
        require(urls.all { it.startsWith("https://") }) { "Only HTTPS is allowed" }
        require(date != null || urls.none { DatedAddress.PLACE in it }) { "The date has no pattern" }
        val hasTilePlaces = urls.all { url -> TILE_PLACES.all { it in url } }
        require(strategy != DownloadStrategy.XYZ_TILES || (tiles != null && hasTilePlaces)) { "Incomplete tile server" }
    }

    public companion object {
        private const val DEFAULT_LANGUAGE = "en"

        /** Where the key of the user goes in an address. It is only put there to download. */
        public const val KEY_PLACE: String = "{key}"

        /** Where the zoom, the column and the row of a tile go in the address of a tile server. */
        public val TILE_PLACES: List<String> = listOf("{z}", "{x}", "{y}")
    }
}

/** A rectangle on the map. [west] is greater than [east] when it crosses the antimeridian. */
public data class BoundingBox(
    public val southWest: LatLonE7,
    public val northEast: LatLonE7,
) {
    init {
        require(southWest.latE7 <= northEast.latE7) { "South is above north" }
    }

    public val west: Double
        get() = southWest.longitude

    public val east: Double
        get() = northEast.longitude

    public val crossesAntimeridian: Boolean
        get() = southWest.lonE7 > northEast.lonE7

    /** It goes around the globe, or almost: some maps leave out a strip of the ocean. */
    public val isWorld: Boolean
        get() = !crossesAntimeridian && east - west >= ALMOST_A_TURN

    public companion object {
        /** As far as the maps of the web reach: their projection never gets to the poles. */
        public const val MAX_LATITUDE: Double = 85.05112
        private const val MAX_LONGITUDE = 180.0
        private const val ALMOST_A_TURN = 350.0

        public val WORLD: BoundingBox =
            BoundingBox(
                LatLonE7.ofDegrees(-MAX_LATITUDE, -MAX_LONGITUDE),
                LatLonE7.ofDegrees(MAX_LATITUDE, MAX_LONGITUDE),
            )
    }
}

/** States of a region download (SDD §11.5). */
public enum class RegionStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    COMPLETED,
    RETRYABLE_ERROR,
    FATAL_ERROR,
    OUTDATED,
    CANCELLED,
}

/** A map area on the phone. */
public data class OfflineRegion(
    public val id: RegionId,
    public val sourceId: MapSourceId,
    public val look: MapLook,
    public val name: String,
    public val bounds: BoundingBox,
    public val minZoom: Int,
    public val maxZoom: Int,
    public val status: RegionStatus,
    /** Where the map is. While a newer one is downloaded, this one is still here. */
    public val filePath: String? = null,
    public val sizeBytes: Long = 0,
    /** Which of the versions of the source this map is, if the source tells them apart. */
    public val version: String? = null,
    public val downloadedAt: Instant? = null,
    /** The stable code of what stopped the last download. Without it, a paused region is waiting for the user. */
    public val errorCode: String? = null,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(minZoom in ZOOMS && maxZoom in ZOOMS && minZoom <= maxZoom) { "Zoom out of range" }
        require(sizeBytes >= 0) { "Negative size" }
    }
}

private val ZOOMS = 0..24
