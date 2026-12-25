package org.pawtrace.core.domain.backup

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.codec.DocumentLimits
import org.pawtrace.core.common.codec.PasswordCipher
import org.pawtrace.core.domain.sharing.DocumentFormat
import org.pawtrace.core.domain.sharing.toModel

/**
 * The text of one backup (ADR-015): a document in each line. The first one is the configuration, and the rest,
 * if there are more, the history in pieces that fit in the memory.
 *
 * @param password `null` if anyone can read it.
 */
internal class BackupLines(
    private val password: String?,
) {
    private val cipher = PasswordCipher(keepsKey = true)
    private val contents =
        DocumentFormat("pawtrace-backup", VERSION, BackupJson.serializer(), cipher, DocumentLimits.backup)
    private val parts =
        DocumentFormat("pawtrace-history", VERSION, HistoryPartJson.serializer(), cipher, DocumentLimits.backup)

    /** Fails with [AppError.FileTooBig] if nobody could read it afterwards. */
    fun write(content: Backup): AppResult<String> {
        val line = contents.write(BackupJson.of(content), password)
        return if (line.length > MAX_LENGTH) AppResult.Err(AppError.FileTooBig) else AppResult.Ok(line + END)
    }

    fun write(part: HistoryPart): String = parts.write(HistoryPartJson.of(part), password) + END

    fun readContent(line: String): AppResult<Backup> = contents.read(line, password).toModel { it.toModel() }

    fun readPart(line: String): AppResult<HistoryPart> =
        parts.read(line, password).toModel { it.toModel() }.let { part ->
            // The password has already opened the first line, so what is wrong is the file.
            val isDamaged = part is AppResult.Err && part.error == AppError.WrongPassword
            if (isDamaged) AppResult.Err(AppError.DocumentUnreadable) else part
        }

    companion object {
        val MAX_LENGTH = DocumentLimits.backup
        private const val VERSION = 1
        private const val END = "\n"
    }
}
