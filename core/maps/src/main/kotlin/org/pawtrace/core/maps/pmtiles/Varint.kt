package org.pawtrace.core.maps.pmtiles

import java.io.ByteArrayOutputStream

/**
 * Reads numbers of variable length: seven bits in each byte, first the lowest, and one bit that says if there
 * are more.
 */
internal class VarintReader(
    private val bytes: ByteArray,
) {
    private var position = 0

    /** @throws UnreadablePmtiles if there are no more, or if it does not fit in a positive [Long]. */
    fun next(): Long {
        var value = 0L
        for (shift in 0 until Long.SIZE_BITS - 1 step BITS) {
            val byte = bytes.getOrNull(position++) ?: malformed("It ends in the middle of a number")
            value = value or ((byte.toLong() and LOW_BITS) shl shift)
            if (byte >= 0) return value
        }
        malformed("A number that is too long")
    }
}

/** Writes what [VarintReader] reads. */
internal class VarintWriter {
    private val bytes = ByteArrayOutputStream()

    fun add(number: Long) {
        require(number >= 0) { "Negative number" }
        var rest = number
        while (rest > LOW_BITS) {
            bytes.write((rest or MORE).toInt())
            rest = rest ushr BITS
        }
        bytes.write(rest.toInt())
    }

    fun toByteArray(): ByteArray = bytes.toByteArray()
}

private const val BITS = 7
private const val LOW_BITS = 0x7FL
private const val MORE = 0x80L
