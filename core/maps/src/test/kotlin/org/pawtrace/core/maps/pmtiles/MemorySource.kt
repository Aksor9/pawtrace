package org.pawtrace.core.maps.pmtiles

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.security.MessageDigest

/** A source in memory, as strict as a real one. */
internal class MemorySource(
    val bytes: ByteArray,
) : ByteSource {
    override suspend fun read(section: Section): AppResult<ByteArray> =
        if (section.end <= bytes.size) {
            AppResult.Ok(bytes.copyOfRange(section.offset.toInt(), section.end.toInt()))
        } else {
            AppResult.Err(AppError.MapFileDamaged)
        }
}

internal fun referenceFile(name: String): ByteArray =
    checkNotNull(TileIds::class.java.getResourceAsStream("/pmtiles/$name.pmtiles")).use { it.readBytes() }

internal fun <T> AppResult<T>.value(): T =
    when (this) {
        is AppResult.Ok -> value
        is AppResult.Err -> throw AssertionError("$error")
    }

/** What `generate.py` puts in each tile of `leaf-directories.pmtiles`. */
internal fun mixedContent(tileId: Long): ByteArray {
    val hash = MessageDigest.getInstance("SHA-256").digest(tileId.toString().encodeToByteArray())
    val k = hash.first().toUByte().toInt() % 64
    return ByteArray(k + 1) { k.toByte() }
}
