package org.pawtrace.core.maps.pmtiles

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Something that can be read in parts, such as a file on the phone or on a server. */
fun interface ByteSource {
    /** Exactly the bytes of [section]. It is an error if the source ends before. */
    suspend fun read(section: Section): AppResult<ByteArray>
}

/** A file on the phone. */
class FileByteSource(
    file: File,
    private val io: CoroutineDispatcher,
) : ByteSource,
    Closeable {
    private val content = lazy { RandomAccessFile(file, "r").channel }

    override suspend fun read(section: Section): AppResult<ByteArray> =
        withContext(io) {
            try {
                val channel = content.value
                // Before asking for memory, because the length comes from the file.
                if (section.end > channel.size() || section.length > Int.MAX_VALUE) {
                    AppResult.Err(AppError.MapFileDamaged)
                } else {
                    val buffer = ByteBuffer.allocate(section.length.toInt())
                    // Without moving a position that is shared, so several can read at the same time.
                    do {
                        val count = channel.read(buffer, section.offset + buffer.position())
                    } while (count > 0)
                    if (buffer.hasRemaining()) AppResult.Err(AppError.MapFileDamaged) else AppResult.Ok(buffer.array())
                }
            } catch (_: IOException) {
                AppResult.Err(AppError.Storage("read map"))
            }
        }

    override fun close() {
        if (content.isInitialized()) content.value.close()
    }
}
