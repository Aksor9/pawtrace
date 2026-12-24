package org.pawtrace.core.maps.pmtiles

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A map that is being downloaded, in a file beside [target], with notes of what it already has. If the app is
 * closed, the next one with the same [key] continues there (SDD §11.5).
 */
internal class PartialMap(
    private val target: File,
    key: ByteArray,
    noteBytes: Int,
) : Closeable {
    private val file = File("${target.path}.part")
    private val notesFile = File("${target.path}.notes")

    /** What was written with [save] the previous times. */
    val notes: List<ByteBuffer>

    init {
        // The notes are worth nothing without the file.
        if (!file.exists()) notesFile.delete()
    }

    private val noteChannel = RandomAccessFile(notesFile, "rw").channel
    private val channel = RandomAccessFile(file, "rw").channel

    init {
        notes = readNotes(key, noteBytes)
        if (notes.isEmpty()) {
            channel.truncate(0)
            noteChannel.truncate(0)
            noteChannel.writeAll(key, 0)
        }
    }

    private fun readNotes(
        key: ByteArray,
        noteBytes: Int,
    ): List<ByteBuffer> {
        val content = notesFile.readBytes()
        val isSame = content.size >= key.size && content.copyOf(key.size).contentEquals(key)
        val count = if (isSame) (content.size - key.size) / noteBytes else 0
        // The last one can be half written.
        noteChannel.truncate(key.size + count.toLong() * noteBytes)
        return List(count) { ByteBuffer.wrap(content, key.size + it * noteBytes, noteBytes).slice() }
    }

    /** Writes contents at their place, from the start of the tiles, and then the notes that say so. */
    fun save(
        contents: List<Pair<Long, ByteBuffer>>,
        notes: ByteArray,
    ) {
        contents.forEach { (offset, content) -> channel.writeAll(content, PmtilesTail.TILES_OFFSET + offset) }
        // Otherwise, after a power cut there could be notes without their content.
        channel.force(false)
        noteChannel.writeAll(notes, noteChannel.size())
    }

    /** From here on, [target] is a complete map. */
    fun finish(tail: PmtilesTail): PmtilesHeader {
        val header = tail.writeTo(channel)
        Files.move(file.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        notesFile.delete()
        return header
    }

    override fun close() {
        channel.close()
        noteChannel.close()
    }
}
