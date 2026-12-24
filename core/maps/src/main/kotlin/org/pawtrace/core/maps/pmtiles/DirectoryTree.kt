package org.pawtrace.core.maps.pmtiles

/** The directories of a file, compressed. [leaves] is empty if everything fits in the [root]. */
internal class DirectoryTree private constructor(
    val root: ByteArray,
    val leaves: ByteArray,
) {
    companion object {
        /** The header and the root have to be in the first 16 KiB, so that a reader gets them at once. */
        const val HEAD_BYTES: Int = 16_384
        private const val FIRST_LEAF_ENTRIES = 4096

        fun of(entries: List<DirectoryEntry>): DirectoryTree {
            val root = Directory(entries).encode().gzipped()
            var tree = DirectoryTree(root, ByteArray(0))
            var leafEntries = FIRST_LEAF_ENTRIES
            while (PmtilesHeader.SIZE + tree.root.size > HEAD_BYTES) {
                tree = split(entries, leafEntries)
                leafEntries *= 2
            }
            return tree
        }

        private fun split(
            entries: List<DirectoryEntry>,
            leafEntries: Int,
        ): DirectoryTree {
            var end = 0L
            val parts =
                entries.chunked(leafEntries) { part ->
                    val first = part.first().tileId
                    val leaf = Directory(part.toList()).encode().gzipped()
                    val section = Section(end, leaf.size.toLong())
                    end = section.end
                    DirectoryEntry(first, section, runLength = 0) to leaf
                }
            val leaves = ByteArray(end.toInt())
            parts.forEach { (entry, leaf) -> leaf.copyInto(leaves, entry.section.offset.toInt()) }
            return DirectoryTree(Directory(parts.map { it.first }).encode().gzipped(), leaves)
        }
    }
}
