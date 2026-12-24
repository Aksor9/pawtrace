package org.pawtrace.core.maps.download

import kotlinx.coroutines.CoroutineDispatcher
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.InstalledMap
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapQuery
import org.pawtrace.core.domain.map.MapRequest
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.map.MapSpace
import org.pawtrace.core.domain.map.RegionBytes
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.maps.catalogue.SourceAddresses
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.maps.pmtiles.FileByteSource
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId

/** Downloads maps and keeps their files. */
internal class SourceMapDownloader(
    private val files: MapFolder,
    server: MapServer,
    addresses: SourceAddresses,
    settings: SettingsRepository,
    private val io: CoroutineDispatcher,
) : MapDownloader {
    private val origins = DownloadOrigins(files.unfinished, io)
    private val fetcher = MapFetcher(server, addresses, origins, settings, io)

    override suspend fun download(
        request: MapRequest,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit> {
        val target = files.target(request.region.id)
        // If it is there, the process died just before checking it.
        return if (target.exists()) AppResult.Ok(Unit) else fetcher.fetch(request, target, onProgress)
    }

    override suspend fun install(id: RegionId): AppResult<InstalledMap> {
        val target = files.target(id)
        val version = origins.read(id)?.version
        val checked = FileByteSource(target, io).use { map -> PmtilesReader.open(map).flatMap { it.check() } }
        if (checked is AppResult.Err) files.discardUnfinished(id)
        return checked.flatMap { files.install(id, target) }.map { InstalledMap(it.path, it.length(), version) }
    }

    override suspend fun sizes(query: MapQuery): AppResult<MapSizes> = fetcher.sizes(query)

    override suspend fun version(source: MapSource): AppResult<String?> = fetcher.version(source)

    override suspend fun space(): MapSpace = files.space()

    override suspend fun bytesOf(id: RegionId): RegionBytes = files.bytesOf(id)

    override suspend fun discard(
        id: RegionId,
        kept: String?,
    ) = files.discard(id, kept)

    override suspend fun tidy(regions: List<OfflineRegion>) = files.tidy(regions)
}
