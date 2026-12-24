package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.model.BoundingBox
import java.io.File
import java.io.IOException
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
            val cover =
                TileCover.of(area, maxOf(zooms.first, header.minZoom)..minOf(zooms.last, header.maxZoom))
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
     * Downloads the tiles to [target], which only appears when it is complete. After an error, or if it is
     * cancelled, the next time it continues where it was.
     *
     * @param onProgress receives how much of [Extraction.downloadBytes] is already here.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun download(
        extraction: Extraction,
        target: File,
        onProgress: (Long) -> Unit,
    ): AppResult<PmtilesHeader> =
        withContext(io) {
            try {
                PartialMap(target, extraction.key(), Int.SIZE_BYTES).use { partial ->
                    val done = partial.notes.map { it.getInt() }.toSet()
                    val pending = extraction.blocks.withIndex().filter { it.index !in done }
                    var bytes = extraction.downloadBytes - pending.sumOf { it.value.source.length }
                    onProgress(bytes)
                    val error =
                        pending
                            .asFlow()
                            .flatMapMerge(concurrency) { block ->
                                flow { emit(source.read(block.value.source).map { block to it }) }
                            }.buffer(Channel.RENDEZVOUS) // The blocks are big, so they do not wait in memory.
                            .map { result ->
                                result.map { (block, content) ->
                                    partial.save(block.value.cut(content), block.index.toBytes())
                                    bytes += content.size
                                    onProgress(bytes)
                                }
                            }.firstOrNull { it is AppResult.Err }
                    (error ?: AppResult.Ok(Unit)).map { partial.finish(extraction.tail) }
                }
            } catch (_: IOException) {
                AppResult.Err(AppError.Storage("write map"))
            }
        }

    private fun Block.cut(content: ByteArray): List<Pair<Long, ByteBuffer>> =
        pieces.map { (piece, target) ->
            target to ByteBuffer.wrap(content, (piece.offset - source.offset).toInt(), piece.length.toInt()).slice()
        }

    private fun Int.toBytes(): ByteArray = ByteBuffer.allocate(Int.SIZE_BYTES).putInt(this).array()
}
