package org.pawtrace.core.maps.pmtiles

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * These bytes without their compression.
 *
 * @param limit more than this is not a real file: a few bytes can become gigabytes.
 * @throws UnreadablePmtiles if it is not possible.
 */
internal fun ByteArray.unpacked(
    compression: Compression,
    limit: Int,
): ByteArray =
    when (compression) {
        Compression.NONE -> this
        Compression.GZIP -> gunzipped(limit)
        else -> unsupported("Compressed with $compression")
    }

private fun ByteArray.gunzipped(limit: Int): ByteArray {
    val content =
        try {
            GZIPInputStream(inputStream()).use { it.readAtMost(limit + 1) }
        } catch (wrong: IOException) {
            malformed(wrong.message.orEmpty())
        }
    if (content.size > limit) malformed("Too big")
    return content
}

/** Android has `readNBytes` only since version 13. */
private fun GZIPInputStream.readAtMost(limit: Int): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (content.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - content.size()))
        if (count < 0) break
        content.write(buffer, 0, count)
    }
    return content.toByteArray()
}

internal fun ByteArray.gzipped(): ByteArray {
    val packed = ByteArrayOutputStream()
    GZIPOutputStream(packed).use { it.write(this) }
    return packed.toByteArray()
}
