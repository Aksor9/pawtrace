package org.pawtrace.core.domain.map

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

/** Brings maps from their sources, and looks after their files. */
public interface MapDownloader {
    /**
     * Brings the map to a place where nobody draws it yet. After an error, or if it is cancelled, the next time
     * it continues where it was. Fails with [AppError.MapAreaTooBig] if it needs more than
     * [MapRequest.maxBytes].
     */
    public suspend fun download(
        request: MapRequest,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit>

    /**
     * Reads all that was downloaded and, if it is right, puts it at its final place, in one step. If it is not,
     * deletes it and fails with [AppError.MapFileDamaged].
     */
    public suspend fun install(id: RegionId): AppResult<InstalledMap>

    /** How much the map of an area would take, to know it before the download. */
    public suspend fun sizes(query: MapQuery): AppResult<MapSizes>

    /** The version that [source] has now, or `null` if it does not tell them apart. */
    public suspend fun version(source: MapSource): AppResult<String?>

    public suspend fun space(): MapSpace

    /** What [id] has here, installed or half downloaded. */
    public suspend fun bytesOf(id: RegionId): RegionBytes

    /** Deletes all the files of [id] except [kept]. */
    public suspend fun discard(
        id: RegionId,
        kept: String?,
    )

    /** Deletes the files of the regions that are not in [regions], and those that a region no longer uses. */
    public suspend fun tidy(regions: List<OfflineRegion>)
}

public data class MapRequest(
    public val region: OfflineRegion,
    public val source: MapSource,
    public val maxBytes: Long,
)

/** @property maxBytes the sizes that are over it do not matter. */
public data class MapQuery(
    public val source: MapSource,
    public val area: BoundingBox,
    public val maxZoom: Int,
    public val maxBytes: Long,
)

/**
 * What a map takes, in bytes, for each maximum zoom.
 *
 * @property byMaxZoom without those that are over [MapQuery.maxBytes], nor those where the source has nothing.
 * @property isExact or an estimate with the average size of the tiles.
 */
public data class MapSizes(
    public val byMaxZoom: Map<Int, Long>,
    public val isExact: Boolean,
)

/** In bytes or in tiles, depending on how the source gives its maps. */
public data class DownloadProgress(
    public val done: Long,
    public val total: Long,
) {
    /** From 0 to 1. */
    public val fraction: Float
        get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

public data class InstalledMap(
    public val path: String,
    public val sizeBytes: Long,
    /** See [OfflineRegion.version]. */
    public val version: String?,
)

public data class MapSpace(
    /** By all maps, also those that are half downloaded. */
    public val usedBytes: Long,
    /** In the phone. */
    public val freeBytes: Long,
)

public data class RegionBytes(
    public val installed: Long,
    public val unfinished: Long,
)
