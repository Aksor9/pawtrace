package org.pawtrace.core.maps.terrain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.map.MapRegionStore
import org.pawtrace.core.domain.map.Terrain
import org.pawtrace.core.geo.contains
import org.pawtrace.core.maps.pmtiles.FileByteSource
import org.pawtrace.core.maps.pmtiles.PmtilesReader
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.WebMercator
import org.pawtrace.core.maps.pmtiles.decoding
import org.pawtrace.core.maps.pmtiles.unpacked
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import java.io.Closeable
import java.io.File
import kotlin.math.floor

/** Reads the heights in the relief maps that the user has downloaded. A map that cannot be read knows nothing. */
class DownloadedTerrain(
    private val regions: MapRegionStore,
    private val io: CoroutineDispatcher,
) : Terrain {
    private val lock = Mutex()
    private val tiles = RecentTiles()

    override suspend fun heightsM(places: List<LatLonE7>): List<Double?> =
        lock.withLock {
            // The one with the most detail first.
            val maps =
                regions.regions
                    .first()
                    .filter { it.look.kind == MapSourceKind.ELEVATION }
                    .sortedByDescending { it.maxZoom }
                    .mapNotNull { region -> region.filePath?.let { ReliefMap(region, it) } }
            withContext(io) {
                try {
                    places.map { place -> maps.firstNotNullOfOrNull { it.heightM(place) } }
                } finally {
                    maps.forEach { it.close() }
                }
            }
        }

    private inner class ReliefMap(
        private val region: OfflineRegion,
        private val path: String,
    ) : Closeable {
        private val source = FileByteSource(File(path), io)
        private var reader: AppResult<PmtilesReader>? = null

        suspend fun heightM(place: LatLonE7): Double? {
            if (place !in region.bounds) return null
            val side = 1 shl region.maxZoom
            val x = WebMercator.xOf(place.longitude) * side
            val y = WebMercator.yOf(place.latitude) * side
            val column = floor(x).toInt().coerceIn(0, side - 1)
            val row = floor(y).toInt().coerceIn(0, side - 1)
            return tile(TileCoord(region.maxZoom, column, row))?.heightM(x - column, y - row)
        }

        private suspend fun tile(coord: TileCoord): TerrainTile? {
            val key = path to coord
            if (key !in tiles) tiles[key] = read(coord)
            return tiles[key]
        }

        private suspend fun read(coord: TileCoord): TerrainTile? {
            val opened = reader ?: PmtilesReader.open(source).also { reader = it }
            val tile =
                opened.flatMap { map ->
                    map.tile(coord).flatMap { content ->
                        decoding { content?.unpacked(map.header.tileCompression, MAX_BYTES)?.let(TerrainTile::decode) }
                    }
                }
            return (tile as? AppResult.Ok)?.value
        }

        override fun close() = source.close()
    }

    /** Those of the last places, because the next one is almost always in the same tile. Each one takes 1 MB. */
    private class RecentTiles : LinkedHashMap<Pair<String, TileCoord>, TerrainTile?>(MAX_TILES, LOAD, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, TileCoord>, TerrainTile?>?) =
            size > MAX_TILES
    }

    private companion object {
        const val MAX_TILES = 8
        const val LOAD = 0.75f

        /** Of a tile without its compression. */
        const val MAX_BYTES = 1 shl 24
    }
}
