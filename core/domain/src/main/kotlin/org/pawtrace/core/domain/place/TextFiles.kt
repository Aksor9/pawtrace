package org.pawtrace.core.domain.place

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** Reads the small files that the user picks. */
public fun interface TextFiles {
    /**
     * Fails with [AppError.NotFound] if it is no longer there, and with [AppError.FileTooBig] if it can not be
     * what the app expects.
     *
     * @param address where the user has it, as the file picker of the system says it.
     */
    public suspend fun read(address: String): AppResult<String>
}
