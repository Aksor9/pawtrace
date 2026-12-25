package org.pawtrace.core.common.codec

/**
 * Bytes as text with the only characters that a QR code stores in little more than five bits (RFC 9285).
 * With Base64 the code would be a third bigger, and harder to read.
 */
public object Base45 {
    private const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"
    private const val BASE = 45
    private const val BYTE = 256
    private const val PAIR = 2
    private const val CHARS_OF_PAIR = 3
    private const val WRONG = -1

    public fun encode(bytes: ByteArray): String =
        buildString {
            bytes.toList().chunked(PAIR).forEach { group ->
                var value = group.fold(0) { sum, byte -> sum * BYTE + byte.toUByte().toInt() }
                repeat(group.size + 1) {
                    append(ALPHABET[value % BASE])
                    value /= BASE
                }
            }
        }

    /** `null` if it is something else. */
    public fun decode(text: String): ByteArray? {
        val bytes = text.map(ALPHABET::indexOf).chunked(CHARS_OF_PAIR).flatMap(::bytesOf)
        return if (WRONG in bytes) null else ByteArray(bytes.size) { bytes[it].toByte() }
    }

    private fun bytesOf(digits: List<Int>): List<Int> {
        val value = digits.foldRight(0) { digit, sum -> sum * BASE + digit }
        return when {
            digits.any { it < 0 } -> listOf(WRONG)
            digits.size == CHARS_OF_PAIR && value < BYTE * BYTE -> listOf(value / BYTE, value % BYTE)
            digits.size == PAIR && value < BYTE -> listOf(value)
            else -> listOf(WRONG)
        }
    }
}
