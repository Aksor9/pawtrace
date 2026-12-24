package org.pawtrace.core.maps.pmtiles

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.security.MessageDigest

/** The content of a tile, on its way from one file to another. */
internal data class Piece(
    val source: Section,
    /** From the start of the tiles of the new file. */
    val target: Long,
)

/** What one request asks for: several pieces, and maybe something between them that is not needed. */
internal class Block(
    val source: Section,
    val pieces: List<Piece>,
)

/** A part of a map that is ready to be downloaded. */
class Extraction internal constructor(
    internal val blocks: List<Block>,
    internal val tail: PmtilesTail,
    /** See [PmtilesHeader.version]. */
    val sourceVersion: String,
) {
    /** The exact size of the new file. */
    val fileBytes: Long get() = tail.fileLength

    /** What has to come from the source. A bit more than the tiles, to ask for them in fewer requests. */
    val downloadBytes: Long = blocks.sumOf { it.source.length }

    /** The same for two extractions only if they take the same from the same map. */
    internal fun key(): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val numbers = VarintWriter()
        blocks.flatMap { it.pieces }.forEach { (source, target) ->
            numbers.add(source.offset)
            numbers.add(source.length)
            numbers.add(target)
        }
        digest.update(tail.head())
        return digest.digest(numbers.toByteArray())
    }
}

/** Collects the entries that an area needs, in the order of their tiles. */
internal class ExtractionBuilder(
    private val cover: TileCover,
    private val source: PmtilesHeader,
    private val maxBytes: Long,
) {
    private val entries = ArrayList<DirectoryEntry>()

    /** By their place in the source, because several tiles can have the same content. */
    private val pieces = LinkedHashMap<Section, Piece>()
    private var tilesLength = 0L

    fun add(entry: DirectoryEntry): AppResult<Unit> {
        val section = source.tiles.inside(entry.section)?.takeIf { it.length <= PmtilesReader.MAX_BYTES }
        if (section == null) return AppResult.Err(AppError.MapFileDamaged)
        val piece =
            pieces.getOrPut(section) { Piece(section, tilesLength).also { tilesLength += section.length } }
        cover.within(entry.tileId..<entry.tileId + entry.runLength).mapTo(entries) {
            DirectoryEntry(it.first, Section(piece.target, section.length), it.last - it.first + 1)
        }
        return if (tilesLength > maxBytes) AppResult.Err(AppError.MapAreaTooBig) else AppResult.Ok(Unit)
    }

    val isEmpty: Boolean get() = entries.isEmpty()

    /** Of the file with what there is until now, or `null` if there is nothing. */
    fun size(tileSet: TileSet): Long? =
        if (isEmpty) null else PmtilesTail(tileSet, entries.joined(), tilesLength).fileLength

    fun build(tileSet: TileSet): AppResult<Extraction> {
        if (isEmpty) return AppResult.Err(AppError.MapAreaEmpty)
        val tail = PmtilesTail(tileSet, entries.joined(), tilesLength)
        return if (tail.fileLength > maxBytes) {
            AppResult.Err(AppError.MapAreaTooBig)
        } else {
            AppResult.Ok(Extraction(pieces.values.inBlocks(tilesLength), tail, source.version()))
        }
    }
}

/** Big enough to need few requests, and small enough to lose little if the network goes away. */
private const val BLOCK_BYTES = 1 shl 20

/** One part in twenty of the download can be something that is not needed. */
private const val WASTE = 20

private fun Collection<Piece>.inBlocks(totalLength: Long): List<Block> {
    val sorted = sortedBy { it.source.offset }
    val maxGap = sorted.gapWorthFilling(totalLength / WASTE)
    val blocks = ArrayList<Block>()
    var start = 0
    var section = sorted.first().source
    sorted.forEachIndexed { i, piece ->
        val joined = Section(section.offset, maxOf(section.end, piece.source.end) - section.offset)
        val isFar = piece.source.offset - section.end > maxGap
        if (i > start && (isFar || joined.length > BLOCK_BYTES)) {
            blocks += Block(section, sorted.subList(start, i))
            start = i
            section = piece.source
        } else {
            section = joined
        }
    }
    blocks += Block(section, sorted.subList(start, sorted.size))
    return blocks
}

/** The smallest gaps are filled first, until they waste [budget] bytes. */
private fun List<Piece>.gapWorthFilling(budget: Long): Long {
    var rest = budget
    return zipWithNext { a, b -> b.source.offset - a.source.end }
        .filter { it > 0 }
        .sorted()
        .takeWhile {
            rest -= it
            rest >= 0
        }.lastOrNull() ?: 0
}
