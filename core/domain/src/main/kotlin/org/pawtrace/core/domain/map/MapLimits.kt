package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.megabytes
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.RegionId

/** The size that a map can have, and the error if it needs more. */
public data class MapLimit(
    public val bytes: Long,
    public val error: AppError,
)

/** The three limits of a map: its source, all the maps together and the free space of the phone (SDD §12.5). */
public class MapLimits(
    private val settings: SettingsRepository,
    private val downloader: MapDownloader,
) {
    /**
     * The lowest of the limits.
     *
     * @param id the region that is going to be downloaded, if it already exists. What it has here does not
     * count: the new map replaces it.
     */
    public suspend fun of(
        source: MapSource,
        id: RegionId?,
    ): MapLimit =
        listOf(MapLimit(source.policy.maxBytesPerRegion, AppError.MapAreaTooBig), shared(id)).minBy { it.bytes }

    /** What is left for new maps, all together. */
    public suspend fun shared(id: RegionId? = null): MapLimit {
        val values = settings.settings.first()
        val space = downloader.space()
        val own = id?.let { downloader.bytesOf(it) } ?: RegionBytes(0, 0)
        val others = space.usedBytes - own.installed - own.unfinished
        val quota = values[Defaults.MAPS_MAX_STORAGE_MB].megabytes - others
        // The map that it replaces is deleted only at the end.
        val free = space.freeBytes + own.unfinished - values[Defaults.MAPS_FREE_SPACE_MARGIN_MB].megabytes
        return listOf(
            MapLimit(quota.coerceAtLeast(0), AppError.MapStorageFull),
            MapLimit(free.coerceAtLeast(0), AppError.MapNoSpace),
        ).minBy { it.bytes }
    }
}
