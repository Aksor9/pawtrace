package org.pawtrace.core.domain.map

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

public data class CurrentDownload(
    public val region: OfflineRegion,
    /** Not known yet if it is `null`. */
    public val progress: DownloadProgress?,
)

/**
 * Downloads the maps, one after another, and stores the state of each one (SDD §11.5). There has to be only one
 * in the process.
 */
public class RegionDownload(
    private val regions: MapRegionStore,
    private val sources: MapSourceRegistry,
    private val limits: MapLimits,
    private val downloader: MapDownloader,
    private val clock: Clock,
) {
    private val turn = Mutex()
    private val running = MutableStateFlow<RegionId?>(null)
    private val mutableCurrent = MutableStateFlow<CurrentDownload?>(null)

    /** What is downloading now. It is not stored: it ends with the process. */
    public val current: StateFlow<CurrentDownload?> = mutableCurrent.asStateFlow()

    /**
     * Downloads [id], if it is still wanted. If it is cancelled, the next time it goes on where it was.
     *
     * @return how the region is after it. If [isPending], it has to be tried again later.
     */
    public suspend fun run(id: RegionId): OfflineRegion? =
        turn.withLock {
            running.value = id
            try {
                start(id)?.let { complete(it) }
                regions.find(id)
            } catch (stop: CancellationException) {
                // If the user stopped it, its state already says so and this changes nothing.
                withContext(NonCancellable) { regions.record(id, RegionEvent.Interrupted) }
                throw stop
            } finally {
                mutableCurrent.value = null
                running.value = null
            }
        }

    private suspend fun start(id: RegionId): OfflineRegion? =
        regions
            .update(id) { region -> RegionEvent.Started.on(RegionEvent.Unblocked.on(region) ?: region) }
            .getOrNull()

    private suspend fun complete(region: OfflineRegion) {
        mutableCurrent.value = CurrentDownload(region, progress = null)
        val source = sources.sources.first().find { it.id == region.sourceId }
        val downloaded = if (source == null) AppResult.Err(AppError.MapNotAvailable) else download(region, source)
        val result =
            downloaded.flatMap {
                // Meanwhile, the user can have cancelled it.
                if (regions.record(region.id, RegionEvent.Received) == null) return
                downloader.install(region.id)
            }
        val event =
            when (result) {
                is AppResult.Ok -> RegionEvent.Installed(result.value, clock.now())
                is AppResult.Err -> RegionEvent.Failed(result.error)
            }
        regions.record(region.id, event)
    }

    private suspend fun download(
        region: OfflineRegion,
        source: MapSource,
    ): AppResult<Unit> =
        when {
            !source.policy.offlineAllowed -> AppResult.Err(AppError.MapAccessDenied)
            region.maxZoom > source.policy.maxZoomOffline -> TOO_BIG
            else -> download(region, source, limits.of(source, region.id))
        }

    private suspend fun download(
        region: OfflineRegion,
        source: MapSource,
        limit: MapLimit,
    ): AppResult<Unit> {
        val result =
            if (limit.bytes > 0) {
                downloader.download(MapRequest(region, source, limit.bytes)) {
                    mutableCurrent.value = CurrentDownload(region, it)
                }
            } else {
                TOO_BIG
            }
        return if (result == TOO_BIG) AppResult.Err(limit.error) else result
    }

    /** Waits until nothing is writing the files of [id]. */
    internal suspend fun awaitEnd(id: RegionId) {
        running.first { it != id }
    }

    /** Nobody downloads while [action] works. */
    internal suspend fun <T> whileIdle(action: suspend () -> T): T = turn.withLock { action() }

    /** If the process died in the middle of a download, that download seems to go on. */
    internal suspend fun correct(id: RegionId) {
        regions.update(id) { if (running.value == id) null else RegionEvent.Interrupted.on(it) }
    }

    private companion object {
        val TOO_BIG = AppResult.Err(AppError.MapAreaTooBig)
    }
}
