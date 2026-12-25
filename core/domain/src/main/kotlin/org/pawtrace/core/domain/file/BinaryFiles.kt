package org.pawtrace.core.domain.file

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult

/** As [TextFiles], for what is not text, such as an image. */
public fun interface BinaryFiles {
    /** Takes the place of whatever the file had. Fails with [AppError.NotFound] if it is no longer there. */
    public suspend fun write(
        address: String,
        content: ByteArray,
    ): AppResult<Unit>
}
