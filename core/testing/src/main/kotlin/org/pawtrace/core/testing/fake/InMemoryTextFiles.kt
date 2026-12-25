package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.domain.file.TextFiles
import org.pawtrace.core.domain.file.TextOutput

/** An empty address is what the app gives when the phone has nothing to choose files with. */
public class InMemoryTextFiles : TextFiles {
    public val files: MutableMap<String, String> = mutableMapOf()

    /** To keep a reading waiting, as a file of the cloud does. */
    public var beforeReading: suspend (address: String) -> Unit = {}

    override suspend fun read(address: String): AppResult<String> {
        beforeReading(address)
        return files[address]?.let { AppResult.Ok(it) } ?: GONE
    }

    override suspend fun readLines(
        address: String,
        maxLength: Int,
        action: suspend (line: String) -> AppResult<Unit>,
    ): AppResult<Unit> =
        read(address).flatMap { text ->
            text.trimEnd('\n').lines().fold<String, AppResult<Unit>>(DONE) { result, line ->
                result.flatMap { if (line.length > maxLength) AppResult.Err(AppError.FileTooBig) else action(line) }
            }
        }

    override suspend fun write(
        address: String,
        content: suspend (TextOutput) -> AppResult<Unit>,
    ): AppResult<Unit> {
        if (address.isEmpty()) return GONE
        val text = StringBuilder()
        return content { text.append(it) }.also { files[address] = text.toString() }
    }

    private companion object {
        val DONE = AppResult.Ok(Unit)
        val GONE = AppResult.Err(AppError.NotFound("file"))
    }
}
