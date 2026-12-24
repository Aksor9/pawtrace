package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.asFlow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.model.BoundingBox
import java.io.File
import java.nio.ByteBuffer

/**
 * Takes an area from a map that can be as big as the world, reading only what it needs (SDD §12.2). It does the
 * same as `pmtiles extract`.
 *
 * @param concurrency how many requests at the same time.
 */
class PmtilesExtractor(
    private val source: ByteSource,
    private val concurrency: Int,
    private val io: CoroutineDispatcher,
) {
    /**
     * Finds the tiles, so that the size is known before downloading them.
     *
     * @param zooms those that the source does not have are left out.
     * @param maxBytes of the new file.
     */
    suspend fun plan(
        area: BoundingBox,
        zooms: IntRange,
        maxBytes: Long,
    ): AppResult<Extraction> =
        PmtilesReader.open(source).flatMap { reader ->
            val header = reader.header
            val cover = TileCover.of(area, header.within(zooms))
            val builder = ExtractionBuilder(cover, header, maxBytes)
            // Each tile has at least one byte, so this avoids looking for them in vain.
            if (cover.tiles > maxBytes) {
                AppResult.Err(AppError.MapAreaTooBig)
            } else {
                reader
                    .forEachEntry(cover, concurrency, builder::add)
                    .flatMap { reader.metadata() }
                    .flatMap { builder.build(TileSet(header.tileType, header.tileCompression, area, it)) }
            }
        }

    /**
     * The size of the new file for each maximum zoom of [zooms], without those that are over [maxBytes] nor those
     * where the source has nothing.
     */
    suspend fun sizes(
        area: BoundingBox,
        zooms: IntRange,
        maxBytes: Long,
    ): AppResult<Map<Int, Long>> =
        PmtilesReader.open(source).flatMap { reader ->
            val header = reader.header
            val cover = TileCover.of(area, header.within(zooms))
            val builder = ExtractionBuilder(cover, header, maxBytes)
            reader.metadata().flatMap { metadata ->
                val tileSet = TileSet(header.tileType, header.tileCompression, area, metadata)
                val sizes = LinkedHashMap<Int, Long>()
                var zoom = zooms.first
                // The tiles come in the order of their zoom.
                val finishUntil = { next: Int ->
                    for (z in zoom..<next) builder.size(tileSet)?.let { sizes[z] = it }
                    zoom = maxOf(zoom, next)
                }
                val end =
                    reader.forEachEntry(cover, concurrency) { entry ->
                        finishUntil(TileIds.toTile(entry.tileId).z)
                        builder.add(entry)
                    }
                if (end is AppResult.Ok) finishUntil(zooms.last + 1)
                val isEmpty = end is AppResult.Ok && builder.isEmpty
                when {
                    isEmpty -> AppResult.Err(AppError.MapAreaEmpty)
                    end is AppResult.Ok || end == TOO_BIG -> AppResult.Ok(sizes.filterValues { it <= maxBytes })
                    else -> end.map { sizes }
                }
            }
        }

    private fun PmtilesHeader.within(zooms: IntRange) = maxOf(zooms.first, minZoom)..minOf(zooms.last, maxZoom)

    /**
     * Downloads the tiles to [target], which only appears when it is complete. After an error, or if it is
     * cancelled, the next time it continues where it was.
     *
     * @param onProgress receives how much of [Extraction.downloadBytes] is already here.
     */
    suspend fun download(
        extraction: Extraction,
        target: File,
        onProgress: (Long) -> Unit,
    ): AppResult<PmtilesHeader> =
        storing(io) {
            PartialMap(target, extraction.key(), Int.SIZE_BYTES).use { partial ->
                val done = partial.notes.map { it.getInt() }.toSet()
                val pending = extraction.blocks.withIndex().filter { it.index !in done }
                var bytes = extraction.downloadBytes - pending.sumOf { it.value.source.length }
                onProgress(bytes)
                pending
                    .asFlow()
                    .fetchEach(concurrency, fetch = { source.read(it.value.source) }) { (index, block), content ->
                        partial.save(block.cut(content), index.toBytes())
                        bytes += content.size
                        onProgress(bytes)
                        AppResult.Ok(Unit)
                    }.map { partial.finish(extraction.tail) }
            }
        }.flatMap { it }

    private fun Block.cut(content: ByteArray): List<Pair<Long, ByteBuffer>> =
        pieces.map { (piece, target) ->
            target to ByteBuffer.wrap(content, (piece.offset - source.offset).toInt(), piece.length.toInt()).slice()
        }

    private fun Int.toBytes(): ByteArray = ByteBuffer.allocate(Int.SIZE_BYTES).putInt(this).array()

    private companion object {
        val TOO_BIG = AppResult.Err(AppError.MapAreaTooBig)
    }
}
