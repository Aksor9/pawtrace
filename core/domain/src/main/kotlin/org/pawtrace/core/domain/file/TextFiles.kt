package org.pawtrace.core.domain.file

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** The files that the user picks. The address is where they have it, as the file picker of the system says it. */
public interface TextFiles {
    /**
     * Fails with [AppError.NotFound] if it is no longer there, and with [AppError.FileTooBig] if it can not be
     * what the app expects.
     */
    public suspend fun read(address: String): AppResult<String>

    /**
     * Gives each line to [action], without its end, until one fails. For a file that does not fit in the memory.
     * It fails as [read], and with [AppError.FileTooBig] if a line is longer than [maxLength].
     */
    public suspend fun readLines(
        address: String,
        maxLength: Int,
        action: suspend (line: String) -> AppResult<Unit>,
    ): AppResult<Unit>

    /** Takes the place of whatever the file had. */
    public suspend fun write(
        address: String,
        text: String,
    ): AppResult<Unit> =
        write(address) { output ->
            output.write(text)
            AppResult.Ok(Unit)
        }

    /** As the other one, in pieces. If [content] fails, so does this, and the file is left as it was then. */
    public suspend fun write(
        address: String,
        content: suspend (TextOutput) -> AppResult<Unit>,
    ): AppResult<Unit>
}

public fun interface TextOutput {
    public suspend fun write(text: String)
}
