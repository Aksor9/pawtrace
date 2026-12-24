package org.pawtrace.core.maps.http

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.asFlow
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.maps.pmtiles.PmtilesHeader
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.PmtilesWriter
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileCover
import org.pawtrace.core.maps.pmtiles.TileIds
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.fetchEach
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourcePolicy
import java.io.File
import java.security.MessageDigest

/**
 * A server that gives its tiles one by one. It is not a data class, because [template] can have the key of the
 * user, and `toString` would show it.
 *
 * @param template a URL with `{z}`, `{x}` and `{y}`.
 */
class XyzSource(
    val id: MapSourceId,
    private val template: String,
    val policy: MapSourcePolicy,
) {
    init {
        require(PLACES.all { it in template }) { "A URL without the place of the tile" }
    }

    internal fun url(tile: TileCoord): HttpUrl =
        PLACES
            .zip(listOf(tile.z, tile.x, tile.y))
            .fold(template) { url, (place, value) -> url.replace(place, "$value") }
            .toHttpUrl()

    private companion object {
        val PLACES = listOf("{z}", "{x}", "{y}")
    }
}

/**
 * Downloads an area tile by tile, for the servers that have no PMTiles file and allow it (SDD §12.2). It never
 * goes beyond the policy of the source.
 *
 * @param concurrency how many requests at the same time.
 */
class XyzTileDownloader(
    private val server: MapServer,
    private val concurrency: Int,
    private val io: CoroutineDispatcher,
) {
    /**
     * Downloads to [target], which only appears when it is complete. After an error, or if it is cancelled, the
     * next time it continues where it was.
     *
     * @param onProgress receives how many tiles are done, and how many there are.
     */
    suspend fun download(
        source: XyzSource,
        tileSet: TileSet,
        zooms: IntRange,
        target: File,
        onProgress: (Long, Long) -> Unit,
    ): AppResult<PmtilesHeader> {
        val policy = source.policy
        return when {
            !policy.offlineAllowed -> {
                AppResult.Err(AppError.MapAccessDenied)
            }

            zooms.last > policy.maxZoomOffline -> {
                AppResult.Err(AppError.MapAreaTooBig)
            }

            else -> {
                PmtilesWriter.open(target, tileSet, keyOf(source, tileSet, zooms), io).flatMap { writer ->
                    writer.use {
                        val cover = TileCover.of(tileSet.bounds, zooms)
                        fill(writer, source, cover, tileSet.type, onProgress)
                            .flatMap { writer.finish(policy.maxBytesPerRegion) }
                    }
                }
            }
        }
    }

    private suspend fun fill(
        writer: PmtilesWriter,
        source: XyzSource,
        cover: TileCover,
        type: TileType,
        onProgress: (Long, Long) -> Unit,
    ): AppResult<Unit> {
        val maxBytes = source.policy.maxBytesPerRegion
        // Each tile has at least one byte, so this avoids asking for them in vain.
        if (cover.tiles > maxBytes) return AppResult.Err(AppError.MapAreaTooBig)
        onProgress(writer.tiles, cover.tiles)
        return cover.ranges
            .asSequence()
            .flatten()
            .map(TileIds::toTile)
            .filterNot(writer::has)
            .asFlow()
            .fetchEach(concurrency, fetch = { tile(source.url(it), type) }) { tile, content ->
                when {
                    writer.receivedBytes + content.size > maxBytes -> {
                        AppResult.Err(AppError.MapAreaTooBig)
                    }

                    // Surely it is not that the area is empty, but that the address is wrong.
                    writer.receivedBytes == 0L && writer.tiles >= MAX_MISSING -> {
                        AppResult.Err(AppError.MapNotAvailable)
                    }

                    else -> {
                        writer.add(tile, content).map { onProgress(writer.tiles, cover.tiles) }
                    }
                }
            }
    }

    /** Empty if the server does not have the tile, which is normal outside of its area. */
    private suspend fun tile(
        url: HttpUrl,
        type: TileType,
    ): AppResult<ByteArray> {
        val result = server.get(Request.Builder().url(url).build()) { it.content(type) }
        return if (result == AppResult.Err(AppError.MapNotAvailable)) AppResult.Ok(ByteArray(0)) else result
    }

    private fun Response.content(type: TileType): AppResult<ByteArray> {
        val source = body.source()
        if (source.request(PmtilesReader.MAX_BYTES + 1L)) return AppResult.Err(AppError.MapFileDamaged)
        val content = source.readByteArray()
        // Some networks answer everything with their own page.
        val isTile = content.isEmpty() || type.isIn(content)
        return if (isTile) AppResult.Ok(content) else AppResult.Err(AppError.MapFileUnsupported)
    }

    /** Without the URL, so that the download continues if the user changes the key. */
    private fun keyOf(
        source: XyzSource,
        tileSet: TileSet,
        zooms: IntRange,
    ): ByteArray = MessageDigest.getInstance("SHA-256").digest("${source.id} $zooms $tileSet".encodeToByteArray())

    private companion object {
        const val MAX_MISSING = 50
    }
}
