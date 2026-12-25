package org.pawtrace.core.domain.map

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.common.map
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus

/** What the user can do with the maps of the phone (RF-OFF-04, RF-OFF-06). */
public class MapDownloads(
    private val regions: MapRegionStore,
    private val queue: MapDownloadQueue,
    private val downloader: MapDownloader,
    private val download: RegionDownload,
) {
    /** Downloads a new region, when there is network and space. */
    public suspend fun add(region: OfflineRegion): AppResult<Unit> =
        regions.save(region.copy(status = RegionStatus.QUEUED)).map { queue.add(region.id, isUrgent = true) }

    /** Downloads all that [plan] has, as maps with the same name. */
    public suspend fun add(
        plan: MapPlan,
        name: String,
    ): AppResult<Unit> = plan.regions(name).map { add(it) }.find { it is AppResult.Err } ?: AppResult.Ok(Unit)

    /** Goes on after a pause, tries again after an error or brings the new version of an outdated map. */
    public suspend fun resume(id: RegionId): AppResult<Unit> =
        regions.update(id, RegionEvent.Requested::on).map { if (it != null) queue.add(id, isUrgent = true) }

    /** Keeps what is already here. */
    public suspend fun pause(id: RegionId): AppResult<Unit> =
        regions.update(id, RegionEvent.PausedByUser::on).map { if (it != null) queue.remove(id) }

    /** Forgets what is already here, except the map that the region had before. */
    public suspend fun cancel(id: RegionId): AppResult<Unit> =
        regions.update(id, RegionEvent.Cancelled::on).map { region ->
            if (region != null) {
                stop(id)
                downloader.discard(id, kept = region.filePath)
            }
        }

    /** Fails with [AppError.NotFound] if it does not exist. */
    public suspend fun delete(id: RegionId): AppResult<Unit> =
        regions.update(id, RegionEvent.Cancelled::on).flatMap {
            stop(id)
            downloader.discard(id, kept = null)
            regions.delete(id)
        }

    public suspend fun rename(
        id: RegionId,
        name: String,
    ): AppResult<Unit> =
        if (name.isBlank()) {
            AppResult.Err(AppError.InvalidInput("name"))
        } else {
            regions.update(id) { it.copy(name = name.trim()) }.map { }
        }

    /** A file does not say if its images are pictures or heights, so the user can correct what the app believed. */
    public suspend fun changeKind(
        id: RegionId,
        kind: MapSourceKind,
    ): AppResult<Unit> =
        regions
            .update(id) { region ->
                val canChange = MapSourceKind.VECTOR !in setOf(kind, region.look.kind)
                region.copy(look = region.look.copy(kind = kind)).takeIf { canChange }
            }.map { }

    private suspend fun stop(id: RegionId) {
        queue.remove(id)
        download.awaitEnd(id)
    }

    /** For the start of the app: the process can have died at any moment. */
    public suspend fun recover() {
        download.whileIdle { downloader.tidy(regions.regions.first()) }
        regions.regions.first().filter { it.isPending }.forEach {
            download.correct(it.id)
            queue.add(it.id, isUrgent = false)
        }
    }
}

/** The region [id] as it is now. */
internal suspend fun MapRegionStore.find(id: RegionId): OfflineRegion? = regions.first().find { it.id == id }

/** The region after [event], or `null` if it can not happen now. */
internal suspend fun MapRegionStore.record(
    id: RegionId,
    event: RegionEvent,
): OfflineRegion? = update(id, event::on).getOrNull()
