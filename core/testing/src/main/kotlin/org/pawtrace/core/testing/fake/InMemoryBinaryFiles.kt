package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.file.BinaryFiles

/** An empty address is what the app gives when the phone has nothing to choose files with. */
public class InMemoryBinaryFiles : BinaryFiles {
    public val files: MutableMap<String, ByteArray> = mutableMapOf()

    override suspend fun write(
        address: String,
        content: ByteArray,
    ): AppResult<Unit> {
        if (address.isEmpty()) return AppResult.Err(AppError.NotFound("file"))
        files[address] = content
        return AppResult.Ok(Unit)
    }
}
