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
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The files stay in `build/pmtiles`, where CI checks them with the official tool. */
class PmtilesWriterTest {
    private val folder = File("build/pmtiles").apply { mkdirs() }

    @get:Rule
    val temporary = TemporaryFolder()
    private val done = AppResult.Ok(Unit)
    private val metadata = """{"name":"Test","attribution":"© Nobody"}"""
    private val bounds = BoundingBox(LatLonE7(426_000_000, 8_000_000), LatLonE7(427_000_000, 9_000_000))
    private val tileSet = TileSet(TileType.PNG, Compression.NONE, bounds, metadata)

    private suspend fun write(
        file: File,
        tiles: List<Pair<Long, ByteArray>>,
    ): PmtilesHeader =
        open(file).value().use { writer ->
            tiles.forEach { (id, content) -> assertEquals(done, writer.add(TileIds.toTile(id), content)) }
            writer.finish().value()
        }

    private suspend fun open(
        file: File,
        key: String = "key",
    ) = PmtilesWriter.open(file, tileSet, key.encodeToByteArray(), Dispatchers.IO)

    private suspend fun <T> File.read(use: suspend (PmtilesReader) -> T): T =
        FileByteSource(this, Dispatchers.IO).use { use(PmtilesReader.open(it).value()) }

    private suspend fun assertTiles(
        file: File,
        tiles: List<Pair<Long, ByteArray>>,
    ) = file.read { reader ->
        tiles.forEach { (id, content) ->
            assertContentEquals(content, reader.tile(TileIds.toTile(id)).value(), "Tile $id")
        }
    }

    /** The same tiles that the reference file has. */
    private suspend fun referenceTiles(): List<Pair<Long, ByteArray>> {
        val reader = PmtilesReader.open(MemorySource(referenceFile("one-directory"))).value()
        return (0L until TileIds.firstOf(5)).mapNotNull { id ->
            reader.tile(TileIds.toTile(id)).value()?.let { id to it }
        }
    }

    @Test
    fun `it says the same as the library of the authors`() =
        runTest {
            val file = File(folder, "in-order.pmtiles")
            val tiles = referenceTiles()
            val header = write(file, tiles)
            assertTiles(file, tiles)
            val reference = PmtilesReader.open(MemorySource(referenceFile("one-directory"))).value().header
            val expected =
                reference.copy(
                    root = header.root,
                    metadata = header.metadata,
                    leaves = header.leaves,
                    tiles = Section(DirectoryTree.HEAD_BYTES.toLong(), reference.tiles.length),
                    tileType = TileType.PNG,
                    centerZoom = 0,
                )
            assertEquals(expected, header)
            file.read { reader ->
                assertEquals(header, reader.header)
                assertEquals(metadata, reader.metadata().value())
                assertNull(reader.tile(TileCoord(4, 0, 0)).value())
            }
        }

    @Test
    fun `the tiles can arrive in any order, and need several directories`() =
        runTest {
            val file = File(folder, "any-order.pmtiles")
            val tiles = (0L until TileIds.firstOf(8)).map { it to mixedContent(it) }
            val header = write(file, tiles.shuffled(Random(1)))
            assertTrue(header.leaves.length > 0 && !header.isClustered)
            assertEquals(64, header.tileContents)
            assertEquals((1L..64).sum(), header.tiles.length, "Each content is there only once")
            assertTiles(file, tiles)
        }

    @Test
    fun `the directories are byte by byte those of the library of the authors`() {
        listOf("one-directory", "leaf-directories").forEach { name ->
            val bytes = referenceFile(name)
            val root = PmtilesHeader.parse(bytes).root
            val packed = bytes.copyOfRange(root.offset.toInt(), root.end.toInt())
            val plain = packed.unpacked(Compression.GZIP, limit = 1 shl 20)
            assertContentEquals(plain, Directory.decode(plain).encode())
        }
    }

    @Test
    fun `another one continues the work if it has the same key`() =
        runTest {
            val file = File(temporary.root, "map.pmtiles")
            val tiles = (0L until TileIds.firstOf(4)).map { it to mixedContent(it) }
            val missing = TileCoord(4, 3, 3)
            tiles.chunked(20).forEach { part ->
                open(file).value().use { writer ->
                    assertEquals(part.first().first, writer.tiles, "It has the previous ones")
                    part.forEach { (id, content) -> writer.add(TileIds.toTile(id), content).value() }
                    assertTrue(!file.exists(), "It is not a map yet")
                }
            }
            open(file).value().use { writer ->
                assertEquals(tiles.sumOf { it.second.size }.toLong(), writer.receivedBytes)
                assertTrue(writer.has(TileCoord(3, 0, 0)) && !writer.has(missing))
                writer.add(missing, ByteArray(0)).value()
            }
            open(file).value().use { writer ->
                assertTrue(writer.has(missing), "It is not there, but nobody has to ask for it again")
                assertEquals(3, writer.finish().value().maxZoom)
            }
            assertTiles(file, tiles)
            assertContentEquals(arrayOf(file.name), temporary.root.list())
        }

    @Test
    fun `with another key it starts again`() =
        runTest {
            val file = File(temporary.root, "map.pmtiles")
            open(file, "one").value().use { it.add(TileCoord(0, 0, 0), byteArrayOf(1)).value() }
            open(file, "two").value().use { assertEquals(0L to 0L, it.tiles to it.receivedBytes) }
        }

    @Test
    fun `what can not be finished`() =
        runTest {
            open(File(temporary.root, "map.pmtiles")).value().use { writer ->
                writer.add(TileCoord(1, 0, 0), ByteArray(0)).value()
                assertEquals(AppResult.Err(AppError.MapAreaEmpty), writer.finish())
                writer.add(TileCoord(1, 1, 0), ByteArray(9)).value()
                assertEquals(AppResult.Err(AppError.MapAreaTooBig), writer.finish(maxBytes = 16_384))
                writer.finish(maxBytes = 17_000).value()
            }
        }

    @Test
    fun `a file that can not be written`() =
        runTest {
            val result = open(File(temporary.root, "none/map.pmtiles"))
            assertEquals(AppResult.Err(AppError.Storage("write map")), result)
        }
}
