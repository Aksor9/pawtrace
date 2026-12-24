package org.pawtrace.core.mesh.transport

import org.pawtrace.core.domain.protocol.ProtocolProfile

private const val LENGTH_BYTES = 2

/** Frames over TCP and serial (SDD §9.2): the start bytes of the profile, the length and the message. */
internal class FrameCodec(
    profile: ProtocolProfile,
) {
    private val start = profile.frameStart.map(Int::toByte).toByteArray()
    private val headerBytes = start.size + LENGTH_BYTES
    private val lengths = 1..profile.maxFrameBytes
    private var pending = ByteArray(0)

    fun encode(message: ByteArray): ByteArray {
        require(message.size in lengths) { "A message of ${message.size} bytes does not fit in a frame" }
        return start + (message.size ushr Byte.SIZE_BITS).toByte() + message.size.toByte() + message
    }

    /** A node that reads a stream takes these bytes as the start of a frame, and waits for the rest. */
    fun wakeBytes(count: Int): ByteArray = ByteArray(count) { start.first() }

    /** The messages that [bytes] completes. What is left waits for the next call; what is not a frame is dropped. */
    fun decode(bytes: ByteArray): List<ByteArray> {
        pending += bytes
        return generateSequence(::next).toList()
    }

    private fun next(): ByteArray? {
        dropGarbage()
        while (hasHeader() && length() !in lengths) {
            // It looked like a start, but a real one can be right behind it.
            pending = pending.drop(1).toByteArray()
            dropGarbage()
        }
        val end = if (hasHeader()) headerBytes + length() else Int.MAX_VALUE
        if (pending.size < end) return null
        return pending.copyOfRange(headerBytes, end).also { pending = pending.copyOfRange(end, pending.size) }
    }

    /** Leaves [pending] beginning with a start, even if it is only its first byte. */
    private fun dropGarbage() {
        val from = pending.indices.firstOrNull(::isStartAt) ?: pending.size
        pending = pending.copyOfRange(from, pending.size)
    }

    private fun isStartAt(index: Int) =
        start.indices.all { index + it >= pending.size || pending[index + it] == start[it] }

    private fun hasHeader() = pending.size >= headerBytes

    private fun length(): Int =
        (pending[start.size].toUByte().toInt() shl Byte.SIZE_BITS) + pending[start.size + 1].toUByte().toInt()
}
