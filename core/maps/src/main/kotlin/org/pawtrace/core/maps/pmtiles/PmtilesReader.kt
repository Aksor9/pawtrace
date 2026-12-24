package org.pawtrace.core.maps.pmtiles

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

    private suspend fun read(
        whole: Section,
        part: Section,
    ): AppResult<ByteArray> = source.readPart(whole, part)

    companion object {
        /** The specification advises against more than one level, and its own readers accept three. */
        private const val MAX_LEAF_LEVELS = 3

        /** Of a tile, a directory or the metadata. The real ones are at least ten times smaller. */
        private const val MAX_BYTES = 1 shl 24
        private const val MAX_UNPACKED_BYTES = 1 shl 26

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
