package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.ImportedMap
import org.pawtrace.core.domain.map.InstalledMap
import org.pawtrace.core.domain.map.MapDownloadQueue
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapFileImporter
import org.pawtrace.core.domain.map.MapFileRequest
import org.pawtrace.core.domain.map.MapQuery
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.MapRequest
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.map.MapSourceRegistry
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.domain.map.RegionBytes
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

public class InMemoryMapRegionStore : MapRegionStore {
    private val byId = MutableStateFlow(emptyMap<RegionId, OfflineRegion>())
    private val changes = Mutex()

    override val regions: Flow<List<OfflineRegion>> = byId.map { all -> all.values.sortedBy { it.name } }

    override suspend fun save(region: OfflineRegion): AppResult<Unit> = byId.put(region.id, region)

    override suspend fun update(
        id: RegionId,
        change: (OfflineRegion) -> OfflineRegion?,
    ): AppResult<OfflineRegion?> =
        changes.withLock {
            val current = byId.value[id]
            if (current == null) {
                AppResult.Err(AppError.NotFound("region"))
            } else {
                AppResult.Ok(change(current)?.also { byId.put(id, it) })
            }
        }

    override suspend fun delete(id: RegionId): AppResult<Unit> = byId.delete(id, "region")
}

/** Runs nothing: it only remembers what was asked, as `true` if it was urgent. */
public class FakeMapDownloadQueue : MapDownloadQueue {
    public val waiting: MutableMap<RegionId, Boolean> = mutableMapOf()

    override suspend fun add(
        id: RegionId,
        isUrgent: Boolean,
    ) {
        waiting[id] = isUrgent
    }

    override suspend fun remove(id: RegionId) {
        waiting -= id
    }
}

/** Downloads at once and without files, unless the test says something else. */
public class FakeMapDownloader : MapDownloader {
    /** What the next downloads do, in order. */
    public val downloads: ArrayDeque<suspend ((DownloadProgress) -> Unit) -> AppResult<Unit>> = ArrayDeque()

    /** What the next checks find, in order. */
    public val installs: ArrayDeque<AppResult<InstalledMap>> = ArrayDeque()
    public val requests: MutableList<MapRequest> = mutableListOf()
    public val bytes: MutableMap<RegionId, RegionBytes> = mutableMapOf()
    public var space: MapSpace = MapSpace(usedBytes = 0, freeBytes = Long.MAX_VALUE / 2)
    public var version: AppResult<String?> = AppResult.Ok("v1")

    /** What [sizes] answers. */
    public var estimate: (MapQuery) -> AppResult<MapSizes> = { query ->
        AppResult.Ok(MapSizes((0..query.maxZoom).associateWith { 1_000L * (it + 1) }, isExact = true))
    }

    /** What was deleted: the regions, and the file that each one kept. */
    public val discarded: MutableList<Pair<RegionId, String?>> = mutableListOf()

    /** The regions whose files stayed after the last cleaning. */
    public var tidied: List<OfflineRegion>? = null

    override suspend fun download(
        request: MapRequest,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit> {
        requests += request
        return downloads.removeFirstOrNull()?.invoke(onProgress) ?: DONE
    }

    override suspend fun install(id: RegionId): AppResult<InstalledMap> =
        installs.removeFirstOrNull() ?: version.map { InstalledMap("${id.value}-$it.pmtiles", sizeBytes = 1_000, it) }

    override suspend fun sizes(query: MapQuery): AppResult<MapSizes> = estimate(query)

    override suspend fun version(source: MapSource): AppResult<String?> = version

    override suspend fun space(): MapSpace = space

    override suspend fun bytesOf(id: RegionId): RegionBytes = bytes[id] ?: RegionBytes(0, 0)

    override suspend fun discard(
        id: RegionId,
        kept: String?,
    ) {
        discarded += id to kept
    }

    override suspend fun tidy(regions: List<OfflineRegion>) {
        tidied = regions
    }
}

/** Reads nothing: it finds what the test says. */
public class FakeMapFileImporter : MapFileImporter {
    public var result: AppResult<ImportedMap> = AppResult.Err(AppError.MapFileUnsupported)

    /** What it does before the [result]. */
    public var work: suspend ((DownloadProgress?) -> Unit) -> Unit = {}
    public val addresses: MutableList<String> = mutableListOf()

    override suspend fun import(
        request: MapFileRequest,
        onProgress: (DownloadProgress?) -> Unit,
        keep: suspend (ImportedMap) -> AppResult<Unit>,
    ): AppResult<Unit> {
        addresses += request.address
        work(onProgress)
        return result.flatMap { keep(it) }
    }
}

/** @param remote the catalogue that [refresh] finds, or its error. */
public class InMemoryMapSourceRegistry(
    catalogue: List<MapSource> = emptyList(),
    private val remote: AppResult<List<MapSource>> = AppResult.Ok(catalogue),
) : MapSourceRegistry {
    private val catalogued = MutableStateFlow(catalogue)
    private val added = MutableStateFlow(emptyMap<MapSourceId, MapSource>())

    override val sources: Flow<List<MapSource>> =
        combine(catalogued, added) { fromCatalogue, own -> fromCatalogue + own.values }

    override val own: Flow<Set<MapSourceId>> = added.map { it.keys }

    override suspend fun add(
        source: MapSource,
        areTermsAccepted: Boolean,
    ): AppResult<Unit> {
        val taken = source.id in added.value || catalogued.value.any { it.id == source.id }
        return when {
            !areTermsAccepted -> AppResult.Err(AppError.InvalidInput("terms"))
            taken -> AppResult.Err(AppError.InvalidInput("id"))
            else -> added.put(source.id, source)
        }
    }

    override suspend fun remove(id: MapSourceId): AppResult<Unit> = added.delete(id, "map source")

    override suspend fun refresh(): AppResult<Unit> =
        when (remote) {
            is AppResult.Ok -> {
                catalogued.value = remote.value
                DONE
            }

            is AppResult.Err -> {
                remote
            }
        }
}
