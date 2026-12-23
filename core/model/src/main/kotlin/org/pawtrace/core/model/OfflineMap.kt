package org.pawtrace.core.model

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
) {
    init {
        require(names.isNotEmpty() && names.values.none(String::isBlank)) { "Blank name" }
        require(strategy == DownloadStrategy.FILE_IMPORT || urls.isNotEmpty()) { "A remote source needs a URL" }
        require(urls.all { it.startsWith("https://") }) { "Only HTTPS is allowed" }
        require(attribution.isNotBlank()) { "Blank attribution" }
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
    public val name: String,
    public val bounds: BoundingBox,
    public val minZoom: Int,
    public val maxZoom: Int,
    public val status: RegionStatus,
    public val filePath: String? = null,
    public val sizeBytes: Long = 0,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(minZoom in ZOOMS && maxZoom in ZOOMS && minZoom <= maxZoom) { "Zoom out of range" }
        require(sizeBytes >= 0) { "Negative size" }
    }
}

private val ZOOMS = 0..24
