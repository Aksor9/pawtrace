package org.pawtrace.core.maps.importing

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.file.TextOutput
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.Reader

/** What the user picks with the file picker of the system. */
internal class ContentTextFiles(
    private val files: ContentFiles,
) : TextFiles {
    override suspend fun read(address: String): AppResult<String> =
        files.use(address, { openInputStream(it) }) { input ->
            val bytes = input.readUpTo(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) {
                AppResult.Err(AppError.FileTooBig)
            } else {
                // Some programs of Windows write a mark at the beginning.
                AppResult.Ok(bytes.decodeToString().removePrefix(BYTE_ORDER_MARK))
            }
        }

    override suspend fun readLines(
        address: String,
        maxLength: Int,
        action: suspend (line: String) -> AppResult<Unit>,
    ): AppResult<Unit> =
        files.use(address, { openInputStream(it) }) { input ->
            val lines = BoundedLines(input.reader().buffered(), maxLength)
            var result: AppResult<Unit> = AppResult.Ok(Unit)
            do {
                val line = lines.next()
                if (line != null) result = action(line)
            } while (line != null && result is AppResult.Ok)
            if (lines.isTooLong) AppResult.Err(AppError.FileTooBig) else result
        }

    override suspend fun write(
        address: String,
        content: suspend (TextOutput) -> AppResult<Unit>,
    ): AppResult<Unit> =
        files.use(address, { openOutputStream(it, "wt") }) { output ->
            output.writer().buffered().use { writer -> content { writer.write(it) } }
        }

    /** As the ones of Java, but a file without line breaks does not fill the memory. */
    private class BoundedLines(
        private val reader: Reader,
        private val maxLength: Int,
    ) {
        var isTooLong = false
            private set

        /** `null` at the end, or if the line is too long. */
        fun next(): String? {
            val line = StringBuilder()
            var char = reader.read()
            if (char < 0) return null
            while (char >= 0 && char != LINE_FEED && !isTooLong) {
                line.append(char.toChar())
                isTooLong = line.length > maxLength
                char = reader.read()
            }
            return if (isTooLong) null else line.toString().removeSuffix("\r")
        }
    }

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
        const val LINE_FEED = '\n'.code
        const val BYTE_ORDER_MARK = "\uFEFF"

        /** Some 100,000 corners. More of them would make each new position slow. */
        const val MAX_BYTES = 4 shl 20
        const val BLOCK_BYTES = 1 shl 14
    }
}
