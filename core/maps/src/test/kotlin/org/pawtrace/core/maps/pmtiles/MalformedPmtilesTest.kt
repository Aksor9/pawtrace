package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A file can come from anywhere (SDD §15.2, RNF-REL-03). */
class MalformedPmtilesTest {
    private val valid = referenceFile("one-directory")

    private fun open(bytes: ByteArray) = runBlocking { PmtilesReader.open(MemorySource(bytes)) }

    private fun changed(change: ByteBuffer.() -> Unit) =
        valid.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).change() }

    private fun assertDamaged(bytes: ByteArray) = assertEquals(AppResult.Err(AppError.MapFileDamaged), open(bytes))

    @Test
    fun `what is not a map`() {
        assertDamaged(ByteArray(0))
        assertDamaged("<!DOCTYPE html>".padEnd(200).encodeToByteArray())
        assertDamaged(valid.copyOf(PmtilesHeader.SIZE + 5))
    }

    @Test
    fun `a map that the app can not read`() {
        val unsupported = AppResult.Err(AppError.MapFileUnsupported)
        assertEquals(unsupported, open(changed { put(VERSION, 2) }))
        assertEquals(unsupported, open(changed { put(INTERNAL_COMPRESSION, 4) }))
    }

    @Test
    fun `a header with impossible values`() {
        assertDamaged(changed { putLong(ROOT_LENGTH, Long.MAX_VALUE) })
        assertDamaged(changed { putLong(ROOT_LENGTH, -1) })
        assertDamaged(changed { putLong(ROOT_OFFSET, Long.MAX_VALUE) })
        assertDamaged(changed { put(MIN_ZOOM, 9) })
        assertDamaged(changed { putInt(MIN_LATITUDE, 910_000_000) })
    }

    @Test
    fun `directories with impossible values`() {
        val wrong =
            mapOf(
                "nothing" to listOf(),
                "no entries" to listOf(0L),
                "more entries than bytes" to listOf(1_000_000, 1, 1, 1, 1),
                "it ends too soon" to listOf(2, 0, 1, 1),
                "an empty tile" to listOf(1, 0, 1, 0, 1),
                "a first entry after nothing" to listOf(1, 0, 1, 5, 0),
                "the same tile twice" to listOf(2, 7, 0, 1, 1, 5, 5, 1, 0),
                "runs that overlap" to listOf(2, 7, 2, 3, 1, 5, 5, 1, 0),
                "a tile that does not exist" to listOf(1, Long.MAX_VALUE, 1, 5, 1),
                "a run without end" to listOf(1, 7, Long.MAX_VALUE, 5, 1),
                "a section without end" to listOf(1, 7, 1, Long.MAX_VALUE, Long.MAX_VALUE),
            )
        wrong.forEach { (name, numbers) ->
            val result = decoding { Directory.decode(numbers.map(Number::toLong).toVarints()) }
            assertEquals(AppResult.Err(AppError.MapFileDamaged), result, name)
        }
        val endless = ByteArray(20) { -1 }
        assertIs<AppResult.Err>(decoding { Directory.decode(endless) })
    }

    @Test
    fun `a tile outside of the file`() {
        val reader = open(changed { putLong(TILES_LENGTH, 10) }).value()
        val last = runBlocking { reader.tile(TileCoord(4, 15, 0)) }
        assertEquals(AppResult.Err(AppError.MapFileDamaged), last)
    }

    @Test
    fun `a directory that points to itself`() {
        // One entry, for the leaf directory at 0, which is this same directory.
        val loop = listOf(1L, 0, 0, 5, 1).toVarints()
        val header = valid.copyOf(PmtilesHeader.SIZE)
        ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(INTERNAL_COMPRESSION, 1)
            listOf(ROOT_OFFSET, LEAVES_OFFSET).forEach { putLong(it, PmtilesHeader.SIZE.toLong()) }
            listOf(ROOT_LENGTH, LEAVES_LENGTH).forEach { putLong(it, loop.size.toLong()) }
        }
        val reader = open(header + loop).value()
        assertEquals(AppResult.Err(AppError.MapFileDamaged), runBlocking { reader.tile(TileCoord(0, 0, 0)) })
    }

    @Test
    fun `a few bytes that become gigabytes`() {
        val packed = java.io.ByteArrayOutputStream()
        java.util.zip
            .GZIPOutputStream(packed)
            .use { it.write(ByteArray(100_000)) }
        assertEquals(100_000, packed.toByteArray().unpacked(Compression.GZIP, limit = 100_000).size)
        val result = decoding { packed.toByteArray().unpacked(Compression.GZIP, limit = 99_999) }
        assertEquals(AppResult.Err(AppError.MapFileDamaged), result)
    }

    /** RNF-REL-03. Any exception fails the test: only results can come out. */
    @Test
    fun `one hundred thousand wrong files`() {
        val random = Random(42)
        // Without compression, so that the changes reach the directory and not only its checksum.
        val plain = plainFile()
        var opened = 0
        runBlocking {
            repeat(FILES) { round ->
                val bytes = if (round % 4 == 0) random.nextBytes(random.nextInt(300)) else plain.copyOf()
                if (bytes.size >= plain.size) {
                    repeat(random.nextInt(1, 5)) { bytes[random.nextInt(8, bytes.size)] = random.nextInt().toByte() }
                }
                val reader = (PmtilesReader.open(MemorySource(bytes)) as? AppResult.Ok)?.value
                if (reader != null) {
                    opened++
                    repeat(3) { reader.tile(TileIds.toTile(random.nextLong(TileIds.firstOf(6)))) }
                    reader.metadata()
                }
            }
        }
        assertTrue(opened in FILES / 10..FILES * 9 / 10, "Both kinds are needed: $opened opened")
    }

    private fun plainFile(): ByteArray {
        val header = open(valid).value().header
        val packed = valid.copyOfRange(header.root.offset.toInt(), header.root.end.toInt())
        val root = packed.unpacked(Compression.GZIP, limit = 1 shl 16)
        val tiles = valid.copyOfRange(header.tiles.offset.toInt(), header.tiles.end.toInt())
        val start = valid.copyOf(PmtilesHeader.SIZE)
        ByteBuffer.wrap(start).order(ByteOrder.LITTLE_ENDIAN).apply {
            put(INTERNAL_COMPRESSION, 1)
            putLong(ROOT_LENGTH, root.size.toLong())
            putLong(TILES_OFFSET, start.size.toLong() + root.size)
        }
        return start + root + tiles
    }

    private fun List<Long>.toVarints(): ByteArray =
        flatMap { number ->
            generateSequence(number) { (it ushr 7).takeIf { rest -> rest > 0 } }
                .toList()
                .let { parts ->
                    parts.mapIndexed { i, part ->
                        (
                            part and 0x7F or
                                if (i <
                                    parts.lastIndex
                                ) {
                                    0x80
                                } else {
                                    0
                                }
                        ).toByte()
                    }
                }
        }.toByteArray()

    private companion object {
        const val FILES = 100_000

        // Where each field of the header is.
        const val VERSION = 7
        const val ROOT_OFFSET = 8
        const val ROOT_LENGTH = 16
        const val LEAVES_OFFSET = 40
        const val LEAVES_LENGTH = 48
        const val TILES_OFFSET = 56
        const val TILES_LENGTH = 64
        const val INTERNAL_COMPRESSION = 97
        const val MIN_ZOOM = 100
        const val MIN_LATITUDE = 106
    }
}
