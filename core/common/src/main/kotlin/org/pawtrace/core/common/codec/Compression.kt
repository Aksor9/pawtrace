package org.pawtrace.core.common.codec

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

public fun ByteArray.deflated(): ByteArray {
    val output = ByteArrayOutputStream()
    DeflaterOutputStream(output, Deflater(Deflater.BEST_COMPRESSION)).use { it.write(this) }
    return output.toByteArray()
}

/** `null` if it is not compressed, or if there are more than [maxBytes]: a small file can hide a huge one. */
public fun ByteArray.inflated(maxBytes: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    return try {
        InflaterInputStream(inputStream()).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var count = input.read(buffer)
            while (count >= 0 && output.size() <= maxBytes) {
                output.write(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        output.toByteArray().takeIf { it.size <= maxBytes }
    } catch (_: IOException) {
        null
    }
}
