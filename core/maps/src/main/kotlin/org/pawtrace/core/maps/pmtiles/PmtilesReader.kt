package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map

/**
 * Reads a PMTiles file, on the phone or on a server. A file can come from anywhere, so nothing that it says
 * is used without checking it first (SDD §15.2).
 */
class PmtilesReader private constructor(
    private val source: ByteSource,
    val header: PmtilesHeader,
    private val root: Directory,
) {
    /** The last one, because the next tile is often in the same one. */
    @Volatile
    private var lastLeaf: Pair<DirectoryEntry, Directory>? = null

    /** The tile as it is stored, with [PmtilesHeader.tileCompression], or `null` if the file does not have it. */
    suspend fun tile(tile: TileCoord): AppResult<ByteArray?> =
        entryOf(TileIds.of(tile), root, MAX_LEAF_LEVELS).flatMap { entry ->
            if (entry == null) AppResult.Ok(null) else read(header.tiles, entry.section)
        }

    /** A JSON text with the name, the attribution and the layers. */
    suspend fun metadata(): AppResult<String> =
        read(Section(0, Long.MAX_VALUE), header.metadata)
            .flatMap { decoding { it.unpacked(header.internalCompression, MAX_UNPACKED_BYTES).decodeToString() } }

    /** Calls [visit] with the entries of the tiles of [cover], in their order, until it gives an error. */
    internal suspend fun forEachEntry(
        cover: TileCover,
        concurrency: Int,
        visit: suspend (DirectoryEntry) -> AppResult<Unit>,
    ): AppResult<Unit> = forEachEntry(root, MAX_LEAF_LEVELS, Search(cover, concurrency, visit))

    private class Search(
        val cover: TileCover,
        val concurrency: Int,
        val visit: suspend (DirectoryEntry) -> AppResult<Unit>,
    )

    private suspend fun forEachEntry(
        directory: Directory,
        levels: Int,
        search: Search,
    ): AppResult<Unit> =
        directory.touching(search.cover).chunked(search.concurrency).firstError { entries ->
            if (levels == 0 && entries.any { it.isLeaf }) {
                AppResult.Err(AppError.MapFileDamaged)
            } else {
                coroutineScope { entries.map { async { if (it.isLeaf) leaf(it) else null } }.awaitAll() }
                    .zip(entries)
                    .firstError { (leaf, entry) ->
                        leaf?.flatMap { forEachEntry(it, levels - 1, search) } ?: search.visit(entry)
                    }
            }
        }

    private inline fun <T> Iterable<T>.firstError(action: (T) -> AppResult<Unit>): AppResult<Unit> =
        firstNotNullOfOrNull { action(it) as? AppResult.Err } ?: AppResult.Ok(Unit)

    private suspend fun entryOf(
        tileId: Long,
        directory: Directory,
        levels: Int,
    ): AppResult<DirectoryEntry?> {
        val entry = directory.find(tileId)
        return when {
            entry == null || !entry.isLeaf -> AppResult.Ok(entry)

            // A directory can point to itself.
            levels == 0 -> AppResult.Err(AppError.MapFileDamaged)

            else -> leaf(entry).flatMap { entryOf(tileId, it, levels - 1) }
        }
    }

    private suspend fun leaf(entry: DirectoryEntry): AppResult<Directory> {
        lastLeaf?.let { (saved, directory) -> if (saved == entry) return AppResult.Ok(directory) }
        return read(header.leaves, entry.section)
            .flatMap { directory(it, header) }
            .map { directory -> directory.also { lastLeaf = entry to it } }
    }

    /**
     * Reads all the tiles, to know if the file is complete and right. A tile has nothing to compare it with, but
     * its compression or its first bytes show if it is not one.
     */
    suspend fun check(): AppResult<Unit> {
        var tiles = 0L
        val seen = RecentSections()
        return forEachEntry(TileCover.ofAll(header.minZoom..header.maxZoom), concurrency = 1) { entry ->
            tiles += entry.runLength
            if (seen.add(entry.section)) read(header.tiles, entry.section).flatMap(::check) else AppResult.Ok(Unit)
        }.flatMap {
            val isComplete = header.addressedTiles in setOf(0L, tiles)
            if (isComplete) AppResult.Ok(Unit) else AppResult.Err(AppError.MapFileDamaged)
        }
    }

    private fun check(tile: ByteArray): AppResult<Unit> =
        decoding {
            val content = tile.unpacked(header.tileCompression, MAX_UNPACKED_BYTES)
            if (!header.tileType.isIn(content)) malformed("It is not ${header.tileType}")
        }

    /**
     * The content that repeats, such as that of the sea, is not read again. It forgets the oldest one, because a
     * map can have more tiles than fit in the memory of a phone.
     */
    private class RecentSections {
        private val sections =
            object : LinkedHashMap<Section, Unit>() {
                override fun removeEldestEntry(eldest: Map.Entry<Section, Unit>?) = size > MAX_RECENT
            }

        fun add(section: Section): Boolean {
            // Out and in again, so that it is the newest.
            val isNew = sections.remove(section) == null
            sections[section] = Unit
            return isNew
        }
    }

    private suspend fun read(
        whole: Section,
        part: Section,
    ): AppResult<ByteArray> = source.readPart(whole, part)

    companion object {
        /** The specification advises against more than one level, and its own readers accept three. */
        private const val MAX_LEAF_LEVELS = 3

        /** Of a tile, a directory or the metadata. The real ones are at least ten times smaller. */
        internal const val MAX_BYTES = 1 shl 24
        private const val MAX_UNPACKED_BYTES = 1 shl 26
        private const val MAX_RECENT = 1024

        /** Reads the header and the first directory. The source is not closed here. */
        suspend fun open(source: ByteSource): AppResult<PmtilesReader> =
            source
                .read(Section(0, PmtilesHeader.SIZE.toLong()))
                .flatMap { decoding { PmtilesHeader.parse(it) } }
                .flatMap { header ->
                    source
                        .readPart(Section(0, Long.MAX_VALUE), header.root)
                        .flatMap { directory(it, header) }
                        .map { PmtilesReader(source, header, it) }
                }

        private fun directory(
            bytes: ByteArray,
            header: PmtilesHeader,
        ): AppResult<Directory> =
            decoding { Directory.decode(bytes.unpacked(header.internalCompression, MAX_UNPACKED_BYTES)) }

        private suspend fun ByteSource.readPart(
            whole: Section,
            part: Section,
        ): AppResult<ByteArray> {
            val section = whole.inside(part)?.takeIf { it.length <= MAX_BYTES }
            return if (section == null) AppResult.Err(AppError.MapFileDamaged) else read(section)
        }
    }
}
