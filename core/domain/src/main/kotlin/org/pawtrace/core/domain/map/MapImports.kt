package org.pawtrace.core.domain.map

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import kotlin.uuid.Uuid

/** How the last import goes. Once it ends well, the map is in the [MapRegionStore] and there is nothing to say. */
public sealed interface MapImport {
    public data object None : MapImport

    /** @property progress is not always known. */
    public data class Running(
        public val progress: DownloadProgress? = null,
    ) : MapImport

    public data class Failed(
        public val error: AppError,
    ) : MapImport
}

/**
 * Imports the files of the user, one at a time (RF-OFF-05). There has to be only one in the process.
 *
 * @param scope longer than a screen, because a big file takes some minutes.
 */
public class MapImports(
    private val regions: MapRegionStore,
    private val importer: MapFileImporter,
    private val limits: MapLimits,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<MapImport>(MapImport.None)
    private var job: Job? = null

    public val state: StateFlow<MapImport> = mutableState.asStateFlow()

    /** Does nothing if another one is running. */
    public fun start(address: String) {
        val before = mutableState.value
        if (before is MapImport.Running || !mutableState.compareAndSet(before, MapImport.Running())) return
        job =
            scope.launch {
                val result = import(address)
                mutableState.value = if (result is AppResult.Err) MapImport.Failed(result.error) else MapImport.None
            }
    }

    /** Stops what is running, or forgets why the last one failed. */
    public fun clear() {
        job?.cancel()
        mutableState.value = MapImport.None
    }

    private suspend fun import(address: String): AppResult<Unit> {
        val id = RegionId(Uuid.random().toString())
        val limit = limits.shared()
        val result =
            importer.import(MapFileRequest(id, address, limit.bytes), ::report) { regions.save(it.toRegion(id)) }
        return if (result == TOO_BIG) AppResult.Err(limit.error) else result
    }

    private fun report(progress: DownloadProgress?) =
        mutableState.update { if (it is MapImport.Running) MapImport.Running(progress) else it }

    private fun ImportedMap.toRegion(id: RegionId) =
        OfflineRegion(
            id = id,
            sourceId = MapSourceId.FILE,
            look = look,
            name = name,
            bounds = bounds,
            minZoom = zooms.first,
            maxZoom = zooms.last,
            status = RegionStatus.COMPLETED,
            filePath = file.path,
            sizeBytes = file.sizeBytes,
            downloadedAt = clock.now(),
        )

    private companion object {
        val TOO_BIG = AppResult.Err(AppError.MapAreaTooBig)
    }
}
