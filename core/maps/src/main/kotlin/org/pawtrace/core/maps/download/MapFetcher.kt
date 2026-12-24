package org.pawtrace.core.maps.download

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.map.DownloadProgress
import org.pawtrace.core.domain.map.MapDownloader
import org.pawtrace.core.domain.map.MapQuery
import org.pawtrace.core.domain.map.MapRequest
import org.pawtrace.core.domain.map.MapSizes
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.maps.catalogue.SourceAddress
import org.pawtrace.core.maps.catalogue.SourceAddresses
import org.pawtrace.core.maps.http.HttpByteSource
import org.pawtrace.core.maps.http.MapServer
import org.pawtrace.core.maps.http.XyzSource
import org.pawtrace.core.maps.http.XyzTileDownloader
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.Extraction
import org.pawtrace.core.maps.pmtiles.PmtilesExtractor
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.TileCover
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.model.DownloadStrategy
import org.pawtrace.core.model.MapSource
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.TileFormat
import java.io.File

/** Brings the content of the maps from the sources of the catalogue, each one in its way (SDD §12.2). */
internal class MapFetcher(
    private val server: MapServer,
    private val addresses: SourceAddresses,
    private val origins: DownloadOrigins,
    private val settings: SettingsRepository,
    private val io: CoroutineDispatcher,
) {
    /** See [org.pawtrace.core.domain.map.MapDownloader.download]. */
    suspend fun fetch(
        request: MapRequest,
        target: File,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit> =
        when (request.source.strategy) {
            DownloadStrategy.PMTILES_EXTRACT -> extract(request, target, onProgress)
            DownloadStrategy.XYZ_TILES -> collect(request, target, onProgress)
            DownloadStrategy.FILE_IMPORT -> AppResult.Err(AppError.MapNotAvailable)
        }

    private class Plan(
        val address: SourceAddress,
        val extractor: PmtilesExtractor,
        val extraction: Extraction,
    )

    private suspend fun extract(
        request: MapRequest,
        target: File,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit> {
        val id = request.region.id
        val began = origins.read(id)
        val preferred = began?.takeIf { it.failures < PATIENCE }?.address
        val found = addresses.firstThatWorks(request.source, preferred) { plan(request, it) }
        val origin =
            when (found) {
                is AppResult.Ok -> found.value.run { DownloadOrigin(address.name, extraction.sourceVersion) }
                is AppResult.Err -> began?.run { copy(failures = failures + 1) }
            }
        origin?.let { origins.write(id, it) }
        return found.flatMap { plan ->
            val total = plan.extraction.downloadBytes
            plan.extractor.download(plan.extraction, target) { onProgress(DownloadProgress(it, total)) }.map { }
        }
    }

    private suspend fun plan(
        request: MapRequest,
        address: SourceAddress,
    ): AppResult<Plan> {
        val extractor = PmtilesExtractor(HttpByteSource(address.url.toHttpUrl(), server), concurrency(), io)
        return with(request) { extractor.plan(region.bounds, region.zooms, maxBytes) }
            .map { Plan(address, extractor, it) }
    }

    private suspend fun concurrency(): Int = settings.settings.first()[Defaults.MAPS_DOWNLOAD_CONCURRENCY]

    /** Tile by tile. All its addresses give the same tiles, so it goes on with any of them. */
    private suspend fun collect(
        request: MapRequest,
        target: File,
        onProgress: (DownloadProgress) -> Unit,
    ): AppResult<Unit> {
        val source = request.source
        val policy = source.policy.copy(maxBytesPerRegion = request.maxBytes)
        val downloader = XyzTileDownloader(server, concurrency(), io)
        return addresses
            .firstThatWorks(source) { address ->
                val tiles = XyzSource(source.id, address.url, policy)
                downloader.download(tiles, source.tileSet(request.region), request.region.zooms, target) { done, all ->
                    onProgress(DownloadProgress(done, all))
                }
            }.map { }
    }

    private fun MapSource.tileSet(region: OfflineRegion): TileSet {
        val metadata =
            buildJsonObject {
                put("name", region.name)
                put("attribution", attribution)
            }
        return TileSet(checkNotNull(tiles).format.type, Compression.NONE, region.bounds, "$metadata")
    }

    /** See [org.pawtrace.core.domain.map.MapDownloader.sizes]. */
    suspend fun sizes(query: MapQuery): AppResult<MapSizes> =
        when (query.source.strategy) {
            DownloadStrategy.PMTILES_EXTRACT -> {
                addresses.firstThatWorks(query.source) { address ->
                    PmtilesExtractor(HttpByteSource(address.url.toHttpUrl(), server), concurrency(), io)
                        .sizes(query.area, 0..query.maxZoom, query.maxBytes)
                        .map { MapSizes(it, isExact = true) }
                }
            }

            DownloadStrategy.XYZ_TILES -> {
                AppResult.Ok(MapSizes(query.averageSizes(), isExact = false))
            }

            DownloadStrategy.FILE_IMPORT -> {
                AppResult.Err(AppError.MapNotAvailable)
            }
        }

    private fun MapQuery.averageSizes(): Map<Int, Long> {
        val averages = checkNotNull(source.tiles).averageBytes.toSortedMap()
        var bytes = 0L
        return (0..maxZoom)
            .associateWith { zoom ->
                val average = averages.filterKeys { it <= zoom }.values.lastOrNull() ?: averages.values.first()
                bytes += TileCover.of(area, zoom..zoom).tiles * average
                bytes
            }.filterValues { it <= maxBytes }
    }

    /** See [org.pawtrace.core.domain.map.MapDownloader.version]. */
    suspend fun version(source: MapSource): AppResult<String?> =
        if (source.strategy == DownloadStrategy.PMTILES_EXTRACT) {
            addresses.firstThatWorks(source) { address ->
                PmtilesReader.open(HttpByteSource(address.url.toHttpUrl(), server)).map { it.header.version() }
            }
        } else {
            AppResult.Ok(null)
        }

    private companion object {
        /** After these failures of an address, the others are tried, although the download has to start again. */
        const val PATIENCE = 3

        val OfflineRegion.zooms get() = minZoom..maxZoom

        val TileFormat.type
            get() =
                when (this) {
                    TileFormat.PNG -> TileType.PNG
                    TileFormat.JPEG -> TileType.JPEG
                    TileFormat.WEBP -> TileType.WEBP
                }
    }
}
