package org.pawtrace.core.maps.pmtiles

/** Where some tiles are, or another directory with more of them. */
internal data class DirectoryEntry(
    /** The first tile. */
    val tileId: Long,
    /** From the start of the tiles, or of the leaf directories if [isLeaf]. */
    val section: Section,
    /** How many consecutive tiles have this same content. */
    val runLength: Long,
) {
    val isLeaf: Boolean get() = runLength == 0L
}

/** A list of entries, sorted by tile. */
internal class Directory(
    val entries: List<DirectoryEntry>,
) {
    /** The entry of a tile, or of the leaf directory where it could be. */
    fun find(tileId: Long): DirectoryEntry? {
        val found = entries.binarySearchBy(tileId) { it.tileId }
        // If it is not there, the search says where it would go: after the last one that is lower.
        val entry = entries.getOrNull(if (found >= 0) found else -found - 2)
        return entry?.takeIf { it.isLeaf || tileId < it.tileId + it.runLength }
    }

    /** The entries with some tile of [cover], or that lead to them. */
    fun touching(cover: TileCover): List<DirectoryEntry> =
        entries.filterIndexed { i, entry ->
            val nextLeaf = entries.getOrNull(i + 1)?.tileId ?: TileIds.end
            val end = if (entry.isLeaf) nextLeaf else entry.tileId + entry.runLength
            cover.within(entry.tileId..<end).isNotEmpty()
        }

    fun encode(): ByteArray {
        val writer = VarintWriter()
        writer.add(entries.size.toLong())
        entries.forEachIndexed { i, entry -> writer.add(entry.tileId - (entries.getOrNull(i - 1)?.tileId ?: 0)) }
        entries.forEach { writer.add(it.runLength) }
        entries.forEach { writer.add(it.section.length) }
        entries.forEachIndexed { i, entry ->
            // Zero means right after the previous one, so the rest start at one.
            val follows = entry.section.offset == entries.getOrNull(i - 1)?.section?.end
            writer.add(if (follows) 0 else entry.section.offset + 1)
        }
        return writer.toByteArray()
    }

    companion object {
        /** Each entry has four numbers, and each number has at least one byte. */
        private const val MIN_ENTRY_BYTES = 4

        /** @throws UnreadablePmtiles if [bytes], without compression, are not a directory. */
        fun decode(bytes: ByteArray): Directory {
            val reader = VarintReader(bytes)
            val count = reader.next()
            if (count !in 1..bytes.size / MIN_ENTRY_BYTES) malformed("Impossible number of entries")
            val numbers = List(FIELDS) { LongArray(count.toInt()) { reader.next() } }
            val (steps, runLengths, lengths, offsets) = numbers
            val entries = ArrayList<DirectoryEntry>(count.toInt())
            var free = 0L
            var next = 0L
            for (i in steps.indices) {
                val tileId = (entries.lastOrNull()?.tileId ?: 0) + steps[i]
                // Not lower than the end of the previous one, and with room for all its tiles.
                if (tileId < free || tileId >= TileIds.end ||
                    runLengths[i] > TileIds.end - tileId
                ) {
                    malformed("Wrong tile")
                }
                if (lengths[i] == 0L || (offsets[i] == 0L && i == 0)) malformed("An entry without content")
                val offset = if (offsets[i] == 0L) next else offsets[i] - 1
                val section = checked { Section(offset, lengths[i]) }
                entries += DirectoryEntry(tileId, section, runLengths[i])
                free = tileId + maxOf(1, runLengths[i])
                next = section.end
            }
            return Directory(entries)
        }

        /** Steps between tiles, run lengths, lengths and offsets. */
        private const val FIELDS = 4
    }
}
