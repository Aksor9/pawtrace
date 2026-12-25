package org.pawtrace.core.maps.terrain

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.maps.pmtiles.Compression
import org.pawtrace.core.maps.pmtiles.PmtilesWriter
import org.pawtrace.core.maps.pmtiles.TileCoord
import org.pawtrace.core.maps.pmtiles.TileSet
import org.pawtrace.core.maps.pmtiles.TileType
import org.pawtrace.core.maps.pmtiles.UnreadablePmtiles
import org.pawtrace.core.maps.pmtiles.value
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MapLook
import org.pawtrace.core.model.MapSourceId
import org.pawtrace.core.model.MapSourceKind
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.RegionId
import org.pawtrace.core.model.RegionStatus
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.floor
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadedTerrainTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val regions = InMemoryMapRegionStore()
    private val terrain = DownloadedTerrain(regions, Dispatchers.IO)
    private val east = BoundingBox(LatLonE7.ofDegrees(0.0, 0.0), LatLonE7.ofDegrees(80.0, 90.0))

    private fun picture(
        width: Int,
        height: Int = width,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
        heightM: (column: Int, row: Int) -> Double,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (column in 0 until width) {
            for (row in 0 until height) {
                val value = heightM(column, row) + 32_768
                val whole = floor(value).toInt()
                bitmap.setPixel(column, row, Color.rgb(whole / 256, whole % 256, ((value - whole) * 256).toInt()))
            }
        }
        return ByteArrayOutputStream()
            .also { bitmap.compress(format, 100, it) }
            .toByteArray()
    }

    private suspend fun download(
        id: String,
        zoom: Int,
        tiles: Map<TileCoord, ByteArray>,
        kind: MapSourceKind = MapSourceKind.ELEVATION,
    ): File {
        val file = folder.root.resolve("$id.pmtiles")
        val tileSet = TileSet(TileType.PNG, Compression.NONE, east, "{}")
        PmtilesWriter.open(file, tileSet, id.encodeToByteArray(), Dispatchers.IO).value().use { writer ->
            tiles.forEach { (tile, content) -> assertEquals(AppResult.Ok(Unit), writer.add(tile, content)) }
            writer.finish().value()
        }
        val look = MapLook(kind, "© Nobody")
        val region =
            OfflineRegion(
                RegionId(id),
                MapSourceId(id),
                look,
                id,
                east,
                minZoom = zoom,
                maxZoom = zoom,
                RegionStatus.COMPLETED,
                filePath = file.path,
            )
        regions.save(region)
        return file
    }

    private suspend fun heightAt(
        latitude: Double,
        longitude: Double,
    ) = terrain.heightsM(listOf(LatLonE7.ofDegrees(latitude, longitude))).single()

    @Test
    fun `it reads the height between the pixels`() =
        runTest {
            // From the west to the east of the tile it goes up from -8 to 504 metres.
            download("relief", 2, mapOf(TileCoord(2, 2, 1) to picture(64) { column, _ -> column * 8.0 + 4 - 8 }))
            assertEquals(120.0, heightAt(40.0, 22.5)!!, 0.1)
            assertEquals(248.0, heightAt(40.0, 45.0)!!, 0.1)
            assertEquals(249.0, heightAt(40.0, 45.0 + 90.0 / 512)!!, 0.1)
            // At its border there is nothing to compare it with.
            assertEquals(-4.0, heightAt(40.0, 0.0)!!, 0.1)
            assertEquals(500.0, heightAt(40.0, 89.99)!!, 0.1)
        }

    @Test
    fun `the one with the most detail wins, and what no map knows is unknown`() =
        runTest {
            assertNull(heightAt(40.0, 10.0))
            // As the tiles of Mapterhorn.
            val webp = picture(2, format = Bitmap.CompressFormat.WEBP_LOSSLESS) { _, _ -> 200.5 }
            download("far", 1, mapOf(TileCoord(1, 1, 0) to picture(2) { _, _ -> 100.0 }))
            download("near", 2, mapOf(TileCoord(2, 2, 1) to webp))
            download("base", 3, mapOf(TileCoord(3, 4, 3) to picture(2) { _, _ -> 9.0 }), MapSourceKind.RASTER)
            val places = listOf(40.0 to 10.0, 75.0 to 10.0, 40.0 to -10.0)
            val heights =
                terrain.heightsM(
                    places.map { (latitude, longitude) ->
                        LatLonE7.ofDegrees(latitude, longitude)
                    },
                )
            assertEquals(listOf(200.5, 100.0, null), heights)
        }

    @Test
    fun `a map that cannot be read knows nothing`() =
        runTest {
            val broken = "\u0089PNG and nothing else".toByteArray(Charsets.ISO_8859_1)
            download("relief", 2, mapOf(TileCoord(2, 2, 1) to broken))
            assertNull(heightAt(40.0, 10.0))
            assertNull(heightAt(75.0, 10.0))
            download("gone", 3, mapOf(TileCoord(3, 4, 3) to picture(2) { _, _ -> 9.0 })).delete()
            assertNull(heightAt(40.0, 10.0))
        }

    @Test
    fun `only the last tiles stay in memory`() =
        runTest {
            val tiles = (8..15).flatMap { x -> (0..7).map { TileCoord(4, x, it) } }
            download("relief", 4, tiles.associateWith { tile -> picture(1) { _, _ -> tile.x * 10.0 + tile.y } })
            val places = listOf(1.0, 24.0, 47.0, 70.0).map { LatLonE7.ofDegrees(30.0, it) }
            val expected = listOf(86.0, 96.0, 106.0, 116.0)
            assertEquals(expected, terrain.heightsM(places))
            assertEquals(expected.reversed(), terrain.heightsM(places.reversed()))
        }

    @Test
    fun `a picture that is not a tile is not read`() {
        val sizes = listOf(picture(1_025, 1) { _, _ -> 0.0 }, picture(1_025) { _, _ -> 0.0 }, byteArrayOf(1, 2, 3))
        sizes.forEach { assertFailsWith<UnreadablePmtiles> { TerrainTile.decode(it) } }
    }
}
