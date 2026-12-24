package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.BoundingBox
import org.pawtrace.core.model.LatLonE7
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/** What all the tiles of a file have in common. */
data class TileSet(
    val type: TileType,
    val compression: Compression,
    val bounds: BoundingBox,
    /** A JSON text with the name, the attribution and the layers. */
    val metadata: String,
)

/**
 * Writes a PMTiles file with tiles that arrive one by one, in any order.
 *
 * The tiles go to their final place at once, after the room for the header, so the file never needs twice its
 * space. It only appears with its name when it is complete. If the work stops before, another writer with the
 * same key continues it. Only one call at a time.
 */
class PmtilesWriter private constructor(
    private val partial: PartialMap,
    private val tileSet: TileSet,
    private val io: CoroutineDispatcher,
) : Closeable {
    private val sections = HashMap<Long, Section>()

    /** Many tiles are the same, such as those of the sea. */
    private val contents = HashMap<ByteBuffer, Section>()
    private var end = 0L

    /** What is not in the file yet. To write each tile alone would be slow. */
    private val waiting = ArrayList<Pair<Long, ByteBuffer>>()
    private val notes = ByteArrayOutputStream()
    private var waitingBytes = 0

    /** How many it has, together with those that the source does not have. */
    val tiles: Long get() = sections.size.toLong()

    /** What the tiles added up to, before putting together those that are the same. */
    var receivedBytes: Long = 0
        private set

    init {
        partial.notes.forEach { note ->
            val tileId = note.getLong()
            val section = Section(note.getLong(), note.getInt().toLong())
            remember(tileId, section, note.slice())
        }
    }

    private fun remember(
        tileId: Long,
        section: Section,
        hash: ByteBuffer,
    ) {
        sections[tileId] = section
        contents.putIfAbsent(hash, section)
        end = maxOf(end, section.end)
        receivedBytes += section.length
    }

    /** If [add] already received it, also in the previous times. */
    fun has(tile: TileCoord): Boolean = TileIds.of(tile) in sections

    /** @param content as it has to be stored, with [TileSet.compression]. Empty if the source has no such tile. */
    suspend fun add(
        tile: TileCoord,
        content: ByteArray,
    ): AppResult<Unit> {
        val hash = MessageDigest.getInstance(HASH).digest(content)
        val key = ByteBuffer.wrap(hash)
        val section = contents[key] ?: Section(end, content.size.toLong())
        if (key !in contents) waiting += section.offset to ByteBuffer.wrap(content)
        val note = ByteBuffer.allocate(NOTE_BYTES).putLong(TileIds.of(tile))
        notes.write(
            note
                .putLong(section.offset)
                .putInt(content.size)
                .put(hash)
                .array(),
        )
        remember(TileIds.of(tile), section, key)
        waitingBytes += NOTE_BYTES + content.size
        return if (waitingBytes < BATCH_BYTES) AppResult.Ok(Unit) else storing(io) { save() }
    }

    private fun save() {
        if (notes.size() > 0) partial.save(waiting, notes.toByteArray())
        waiting.clear()
        notes.reset()
        waitingBytes = 0
    }

    /** Writes everything else. After this, the file is a map. */
    suspend fun finish(maxBytes: Long = Long.MAX_VALUE): AppResult<PmtilesHeader> {
        val entries =
            sections
                .filterValues { it.length > 0 }
                .toSortedMap()
                .map { (tileId, section) -> DirectoryEntry(tileId, section, 1) }
        val tail = if (entries.isEmpty()) null else PmtilesTail(tileSet, entries.joined(), end)
        return when {
            tail == null -> {
                AppResult.Err(AppError.MapAreaEmpty)
            }

            tail.fileLength > maxBytes -> {
                AppResult.Err(AppError.MapAreaTooBig)
            }

            else -> {
                storing(io) {
                    save()
                    partial.finish(tail)
                }
            }
        }
    }

    /** Without [finish], it keeps what it has for the next time. */
    override fun close() =
        partial.use {
            try {
                save()
            } catch (_: IOException) {
                // Those tiles will be asked for again.
            }
        }

    companion object {
        private const val HASH = "SHA-256"
        private const val HASH_BYTES = 32

        /** The number of the tile, where its content is, how long, and its hash. */
        private const val NOTE_BYTES = Long.SIZE_BYTES + Long.SIZE_BYTES + Int.SIZE_BYTES + HASH_BYTES
        private const val BATCH_BYTES = 1 shl 20

        /** @param key identifies the work: with another one, it starts again. */
        suspend fun open(
            target: File,
            tileSet: TileSet,
            key: ByteArray,
            io: CoroutineDispatcher,
        ): AppResult<PmtilesWriter> = storing(io) { PmtilesWriter(PartialMap(target, key, NOTE_BYTES), tileSet, io) }
    }
}

/** Does something with a file that can fail, for example because the phone is full. */
internal suspend fun <T> storing(
    io: CoroutineDispatcher,
    write: suspend CoroutineScope.() -> T,
): AppResult<T> =
    withContext(io) {
        try {
            AppResult.Ok(write())
        } catch (_: IOException) {
            AppResult.Err(AppError.Storage("write map"))
        }
    }

/** One entry for all the consecutive tiles with the same content. */
internal fun List<DirectoryEntry>.joined(): List<DirectoryEntry> {
    val joined = ArrayList<DirectoryEntry>()
    for (entry in this) {
        val last = joined.lastOrNull()
        if (last != null && last.section == entry.section && last.tileId + last.runLength == entry.tileId) {
            joined[joined.lastIndex] = last.copy(runLength = last.runLength + entry.runLength)
        } else {
            joined += entry
        }
    }
    return joined
}

/**
 * Everything of a file except its tiles, when those are already written from [TILES_OFFSET]: the leaf
 * directories and the metadata go after them, and the header and the root in the room at the start.
 *
 * @param entries sorted by tile, whose sections cover [tilesLength] bytes.
 */
internal class PmtilesTail(
    private val tileSet: TileSet,
    private val entries: List<DirectoryEntry>,
    private val tilesLength: Long,
) {
    private val directories = DirectoryTree.of(entries)
    private val metadata = tileSet.metadata.encodeToByteArray().gzipped()

    /** Of the complete file. */
    val fileLength: Long = TILES_OFFSET + tilesLength + directories.leaves.size + metadata.size

    private val header = header()

    /** The header and the root. */
    fun head(): ByteArray = (header.encode() + directories.root).copyOf(DirectoryTree.HEAD_BYTES)

    fun writeTo(channel: FileChannel): PmtilesHeader {
        channel.truncate(header.tiles.end)
        channel.writeAll(directories.leaves, header.leaves.offset)
        channel.writeAll(metadata, header.metadata.offset)
        // The header goes last: without it, nobody takes for a map something that is half written.
        channel.force(true)
        channel.writeAll(head(), 0)
        channel.force(true)
        return header
    }

    private fun header(): PmtilesHeader {
        val tiles = Section(TILES_OFFSET, tilesLength)
        val leaves = Section(tiles.end, directories.leaves.size.toLong())
        val minZoom = TileIds.toTile(entries.first().tileId).z
        val bounds = tileSet.bounds.inOnePart()
        return PmtilesHeader(
            root = Section(PmtilesHeader.SIZE.toLong(), directories.root.size.toLong()),
            metadata = Section(leaves.end, metadata.size.toLong()),
            leaves = leaves,
            tiles = tiles,
            addressedTiles = entries.sumOf { it.runLength },
            tileEntries = entries.size.toLong(),
            tileContents =
                entries
                    .distinctBy { it.section.offset }
                    .size
                    .toLong(),
            isClustered = isClustered(),
            internalCompression = Compression.GZIP,
            tileCompression = tileSet.compression,
            tileType = tileSet.type,
            minZoom = minZoom,
            maxZoom = TileIds.toTile(entries.last().tileId).z,
            bounds = bounds,
            centerZoom = minZoom,
            center = tileSet.bounds.middle(),
        )
    }

    /** Each content is right after the previous one, or was already there. */
    private fun isClustered(): Boolean {
        var end = 0L
        return entries.all { entry ->
            val isNext = entry.section.offset == end
            if (isNext) end = entry.section.end
            isNext || entry.section.offset < end
        }
    }

    /** The format has no areas that cross the antimeridian, so they take the whole width of the world. */
    private fun BoundingBox.inOnePart(): BoundingBox =
        if (crossesAntimeridian) {
            BoundingBox(southWest.copy(lonE7 = -HALF_TURN_E7), northEast.copy(lonE7 = HALF_TURN_E7))
        } else {
            this
        }

    private fun BoundingBox.middle(): LatLonE7 {
        val latitude = (southWest.latE7.toLong() + northEast.latE7) / 2
        val longitude = (southWest.lonE7.toLong() + northEast.lonE7) / 2
        val opposite = if (longitude > 0) longitude - HALF_TURN_E7 else longitude + HALF_TURN_E7
        return LatLonE7(latitude.toInt(), (if (crossesAntimeridian) opposite else longitude).toInt())
    }

    companion object {
        const val TILES_OFFSET: Long = DirectoryTree.HEAD_BYTES.toLong()
        private const val HALF_TURN_E7 = 1_800_000_000
    }
}

/** A channel can write less than it is asked to. */
internal fun FileChannel.writeAll(
    content: ByteBuffer,
    offset: Long,
) {
    while (content.hasRemaining()) write(content, offset + content.position())
}

internal fun FileChannel.writeAll(
    content: ByteArray,
    offset: Long,
) = writeAll(ByteBuffer.wrap(content), offset)
