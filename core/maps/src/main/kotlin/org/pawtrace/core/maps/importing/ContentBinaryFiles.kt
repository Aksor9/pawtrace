package org.pawtrace.core.maps.importing

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.file.BinaryFiles

/** Images and the like, where the user says with the file picker of the system. */
internal class ContentBinaryFiles(
    private val files: ContentFiles,
) : BinaryFiles {
    override suspend fun write(
        address: String,
        content: ByteArray,
    ): AppResult<Unit> =
        files.use(address, { openOutputStream(it, "wt") }) { output ->
            output.write(content)
            AppResult.Ok(Unit)
        }
}
