package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionStatus
import kotlin.time.Duration.Companion.days

/** Finds the maps whose source has a newer one. Nothing is downloaded until the user wants it. */
public class MapUpdates(
    private val regions: MapRegionStore,
    private val sources: MapSourceRegistry,
    private val downloader: MapDownloader,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /**
     * Asks the sources of the maps older than `maps.updateAfterDays`. Some sources have a new map every day, and
     * the mountains do not change so often.
     */
    public suspend fun find(): AppResult<Unit> {
        val age = settings.settings.first()[Defaults.MAPS_UPDATE_AFTER_DAYS].days
        val old =
            regions.regions.first().filter { region ->
                val date = region.downloadedAt
                region.status == RegionStatus.COMPLETED && date != null && clock.now() - date >= age
            }
        val known = sources.sources.first()
        return old
            .filter { it.version != null }
            .groupBy { region -> known.find { it.id == region.sourceId } }
            .mapNotNull { (source, maps) ->
                source?.let { downloader.version(it) }?.map { version -> mark(maps, version) }
            }.find { it is AppResult.Err } ?: AppResult.Ok(Unit)
    }

    private suspend fun mark(
        maps: List<OfflineRegion>,
        version: String?,
    ) = maps.filter { version != null && it.version != version }.forEach {
        regions.record(
            it.id,
            RegionEvent.Superseded,
        )
    }
}
