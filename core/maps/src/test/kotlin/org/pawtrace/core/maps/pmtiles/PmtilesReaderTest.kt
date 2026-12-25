package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Files that another program wrote: see `src/test/resources/pmtiles`. */
class PmtilesReaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun open(name: String) = PmtilesReader.open(MemorySource(referenceFile(name))).value()

    private suspend fun PmtilesReader.text(
        z: Int,
        x: Int,
        y: Int,
    ) = tile(TileCoord(z, x, y)).value()?.decodeToString()

    @Test
    fun `the header`() =
        runTest {
            val header = open("one-directory").header
            assertEquals(0..4, header.minZoom..header.maxZoom)
            val bounds = BoundingBox(LatLonE7(426_000_000, 8_000_000), LatLonE7(427_000_000, 9_000_000))
            assertEquals(bounds, header.bounds)
            assertEquals(LatLonE7(426_500_000, 8_500_000) to 3, header.center to header.centerZoom)
            assertEquals(Compression.GZIP to Compression.NONE, header.internalCompression to header.tileCompression)
            assertEquals(TileType.UNKNOWN to true, header.tileType to header.isClustered)
            assertEquals(listOf(340L, 174L, 171L), with(header) { listOf(addressedTiles, tileEntries, tileContents) })
        }

    @Test
    fun `every tile of one directory, also the repeated ones`() =
        runTest {
            val reader = open("one-directory")
            (0L until TileIds.firstOf(5)).map(TileIds::toTile).forEach { (z, x, y) ->
                val expected =
                    when {
                        z == 4 && x == 0 && y == 0 -> null
                        z > 0 && y >= 1 shl (z - 1) -> "sea"
                        else -> "$z/$x/$y"
                    }
                assertEquals(expected, reader.text(z, x, y))
            }
            assertNull(reader.text(5, 3, 3), "It has no such zoom")
        }

    @Test
    fun `every tile of several directories`() =
        runTest {
            val reader = open("leaf-directories")
            for (id in 0L until TileIds.firstOf(8)) {
                assertContentEquals(mixedContent(id), reader.tile(TileIds.toTile(id)).value(), "Tile $id")
            }
        }

    @Test
    fun `checking a map reads each content once`() =
        runTest {
            val whole = MemorySource(referenceFile("one-directory"))
            val read = mutableListOf<Section>()
            val source =
                object : ByteSource {
                    override suspend fun read(section: Section) = whole.read(section).also { read += section }
                }
            val reader = PmtilesReader.open(source).value()
            read.clear()
            assertEquals(AppResult.Ok(Unit), reader.check())
            assertEquals(reader.header.tileContents, read.size.toLong())
        }

    @Test
    fun `the metadata`() =
        runTest {
            val expected = """{"name": "one-directory.pmtiles", "attribution": "Nobody"}"""
            assertEquals(expected, open("one-directory").metadata().value())
        }

    @Test
    fun `a file on the phone`() =
        runTest {
            val file = folder.newFile().apply { writeBytes(referenceFile("one-directory")) }
            FileByteSource(file, Dispatchers.IO).use { source ->
                assertEquals("2/1/1", PmtilesReader.open(source).value().text(2, 1, 1))
                val outside = Section(file.length() - 1, 2)
                assertEquals(AppResult.Err(AppError.MapFileDamaged), source.read(outside))
            }
            FileByteSource(File(folder.root, "none"), Dispatchers.IO).use { source ->
                assertEquals(AppResult.Err(AppError.Storage("read map")), PmtilesReader.open(source))
            }
        }
}
