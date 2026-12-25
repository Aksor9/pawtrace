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

    /** Takes the place of whatever the file had. */
    public suspend fun write(
        address: String,
        text: String,
    ): AppResult<Unit>
}
