package org.pawtrace.core.maps.importing

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.file.TextFiles
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** What the user picks with the file picker of the system. */
internal class ContentTextFiles(
    private val context: Context,
    private val io: CoroutineDispatcher,
) : TextFiles {
    override suspend fun read(address: String): AppResult<String> =
        withContext(io) {
            try {
                val bytes =
                    context.contentResolver
                        .openInputStream(
                            Uri.parse(address),
                        )?.use { it.readUpTo(MAX_BYTES + 1) }
                when {
                    bytes == null -> GONE

                    bytes.size > MAX_BYTES -> AppResult.Err(AppError.FileTooBig)

                    // Some programs of Windows write a mark at the beginning.
                    else -> AppResult.Ok(bytes.decodeToString().removePrefix(BYTE_ORDER_MARK))
                }
            } catch (_: IOException) {
                GONE
            } catch (_: SecurityException) {
                GONE
            }
        }

    /** Without `t`, a longer file would keep its end. */
    override suspend fun write(
        address: String,
        text: String,
    ): AppResult<Unit> =
        withContext(io) {
            try {
                context.contentResolver.openOutputStream(Uri.parse(address), "wt")?.use { output ->
                    output.write(text.encodeToByteArray())
                    AppResult.Ok(Unit)
                } ?: GONE
            } catch (_: IOException) {
                AppResult.Err(AppError.Storage("write file"))
            } catch (_: SecurityException) {
                GONE
            }
        }

    /** The app that gives the file does not always say its size, and it can be a film. */
    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BLOCK_BYTES)
        while (output.size() < limit) {
            val count = read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        val GONE = AppResult.Err(AppError.NotFound("file"))
        const val BYTE_ORDER_MARK = "\uFEFF"

        /** Some 100,000 corners. More of them would make each new position slow. */
        const val MAX_BYTES = 4 shl 20
        const val BLOCK_BYTES = 1 shl 14
    }
}
