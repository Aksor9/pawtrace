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
import kotlin.test.assertTrue

class PmtilesExtractorTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** The one of `extracted.pmtiles`. */
    private val area = box(-20, 30, 15, 55)
    private val world = box(-180, -90, 180, 90)
    private val source = MemorySource(referenceFile("leaf-directories"))
    private val extractor = PmtilesExtractor(source, concurrency = 3, Dispatchers.IO)

    private fun box(
        west: Int,
        south: Int,
        east: Int,
        north: Int,
    ) = BoundingBox(
        LatLonE7.ofDegrees(south.toDouble(), west.toDouble()),
        LatLonE7.ofDegrees(north.toDouble(), east.toDouble()),
    )

    private suspend fun extract(
        bounds: BoundingBox,
        zooms: IntRange,
        file: File = File(folder.root, "map.pmtiles"),
    ): File {
        val plan = extractor.plan(bounds, zooms, Long.MAX_VALUE).value()
        val progress = ArrayList<Long>()
        assertEquals(bounds, extractor.download(plan, file, progress::add).value().bounds)
        assertEquals(plan.fileBytes, file.length(), "The size is known before downloading")
        assertEquals(0L to plan.downloadBytes, progress.first() to progress.last())
        return file
    }

    private fun ByteArray.part(section: Section) = copyOfRange(section.offset.toInt(), section.end.toInt())

    @Test
    fun `it takes the same as the official tool`() =
        runTest {
            val official = referenceFile("extracted")
            val ours = extract(area, 2..6, File("build/pmtiles").resolve("extracted.pmtiles")).readBytes()
            val (expected, actual) = listOf(official, ours).map { PmtilesReader.open(MemorySource(it)).value() }
            assertContentEquals(official.part(expected.header.tiles), ours.part(actual.header.tiles))
            val (directory, ourDirectory) =
                listOf(official to expected, ours to actual).map { (bytes, reader) ->
                    bytes.part(reader.header.root).unpacked(Compression.GZIP, limit = 1 shl 20)
                }
            assertContentEquals(directory, ourDirectory)
            assertEquals(expected.metadata(), actual.metadata())
            val places = with(actual.header) { listOf(root, metadata, leaves, tiles) }
            val official2 =
                expected.header.copy(
                    root = places[0],
                    metadata = places[1],
                    leaves = places[2],
                    tiles = places[3],
                    centerZoom = 2,
                )
            assertEquals(official2, actual.header)
        }

    @Test
    fun `the whole map, with the zooms that it has`() =
        runTest {
            FileByteSource(extract(world, 0..20), Dispatchers.IO).use { copy ->
                val reader = PmtilesReader.open(copy).value()
                assertEquals(0..7, reader.header.minZoom..reader.header.maxZoom)
                for (id in 0L..<TileIds.firstOf(8)) {
                    assertContentEquals(mixedContent(id), reader.tile(TileIds.toTile(id)).value(), "Tile $id")
                }
            }
        }

    @Test
    fun `an area on both sides of the antimeridian`() =
        runTest {
            val fiji = box(176, -20, -178, -15)
            val plan = extractor.plan(fiji, 0..7, Long.MAX_VALUE).value()
            val file = File(folder.root, "fiji.pmtiles")
            val header = extractor.download(plan, file) {}.value()
            assertEquals(listOf(-180.0, 180.0), listOf(header.bounds.west, header.bounds.east))
            assertEquals(LatLonE7.ofDegrees(-17.5, 179.0), header.center)
            FileByteSource(file, Dispatchers.IO).use { copy ->
                val reader = PmtilesReader.open(copy).value()
                listOf(TileCoord(7, 0, 70), TileCoord(7, 127, 70)).forEach {
                    assertContentEquals(mixedContent(TileIds.of(it)), reader.tile(it).value())
                }
            }
        }

    @Test
    fun `the gaps that it downloads are a small part`() =
        runTest {
            // Almost all the contents are in the middle of others, so there are many gaps.
            val plan = extractor.plan(area, 2..6, Long.MAX_VALUE).value()
            val needed = plan.blocks.sumOf { block -> block.pieces.sumOf { it.source.length } }
            assertTrue(plan.downloadBytes in needed..needed * 21 / 20, "${plan.downloadBytes} for $needed")
            assertTrue(plan.blocks.size < 45, "One request for each content would be too many")
        }

    @Test
    fun `more than what is allowed`() =
        runTest {
            val size = extractor.plan(area, 2..6, Long.MAX_VALUE).value().fileBytes
            assertEquals(size, extractor.plan(area, 2..6, maxBytes = size).value().fileBytes)
            val tooBig = AppResult.Err(AppError.MapAreaTooBig)
            assertEquals(tooBig, extractor.plan(area, 2..6, maxBytes = size - 1))
            assertEquals(tooBig, extractor.plan(world, 0..7, maxBytes = 1000), "There are more tiles than bytes")
            assertEquals(tooBig, extractor.plan(area, 2..6, maxBytes = 500), "The tiles alone are more")
        }

    @Test
    fun `an area where the map has nothing`() =
        runTest {
            val empty = AppResult.Err(AppError.MapAreaEmpty)
            assertEquals(empty, extractor.plan(area, 8..12, Long.MAX_VALUE), "It has no such zooms")
            // The only tile that is not there.
            val holes = PmtilesExtractor(MemorySource(referenceFile("one-directory")), 1, Dispatchers.IO)
            assertEquals(empty, holes.plan(box(-179, 84, -170, 85), 4..4, Long.MAX_VALUE))
        }

    @Test
    fun `a phone that can not write`() =
        runTest {
            val plan = extractor.plan(area, 2..6, Long.MAX_VALUE).value()
            val result = extractor.download(plan, File(folder.root, "none/map.pmtiles")) {}
            assertEquals(AppResult.Err(AppError.Storage("write map")), result)
        }

    @Test
    fun `the size with each detail is that of its file`() =
        runTest {
            val sizes = extractor.sizes(area, 0..8, Long.MAX_VALUE).value()
            val files = (0..7).associateWith { extractor.plan(area, 0..it, Long.MAX_VALUE).value().fileBytes }
            // The map ends at zoom 7, so to ask for more adds nothing.
            assertEquals(files + (8 to files.getValue(7)), sizes)

            val limit = files.getValue(4)
            assertEquals(files.filterKeys { it <= 4 }, extractor.sizes(area, 0..8, limit).value())
            assertEquals(emptyMap(), extractor.sizes(area, 0..8, maxBytes = 1).value())
        }

    @Test
    fun `there is no size where the map has nothing`() =
        runTest {
            val empty = AppResult.Err(AppError.MapAreaEmpty)
            assertEquals(empty, extractor.sizes(area, 8..12, Long.MAX_VALUE))
            val damaged =
                PmtilesExtractor(MemorySource(referenceFile("leaf-directories").copyOf(200)), 1, Dispatchers.IO)
            assertEquals(AppResult.Err(AppError.MapFileDamaged), damaged.sizes(area, 0..6, Long.MAX_VALUE))
        }
}
