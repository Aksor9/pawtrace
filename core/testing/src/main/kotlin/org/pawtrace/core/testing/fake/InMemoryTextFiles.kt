package org.pawtrace.core.testing.fake

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.file.TextFiles

/** An empty address is what the app gives when the phone has nothing to choose files with. */
public class InMemoryTextFiles : TextFiles {
    public val files: MutableMap<String, String> = mutableMapOf()

    override suspend fun read(address: String): AppResult<String> = files[address]?.let { AppResult.Ok(it) } ?: GONE

    override suspend fun write(
        address: String,
        text: String,
    ): AppResult<Unit> {
        if (address.isEmpty()) return GONE
        files[address] = text
        return AppResult.Ok(Unit)
    }

    private companion object {
        val GONE = AppResult.Err(AppError.NotFound("file"))
    }
}
