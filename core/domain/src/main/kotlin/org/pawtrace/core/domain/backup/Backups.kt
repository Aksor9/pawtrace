package org.pawtrace.core.domain.backup

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.common.flatMap
import org.pawtrace.core.common.map
import org.pawtrace.core.domain.file.TextFiles

/** Saves in a file what makes another phone work as this one, and puts it back (RF-EXP-03). */
public class Backups(
    private val stores: BackupStores,
    private val files: TextFiles,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider,
) {
    private val collector = BackupCollector(stores, clock)
    private val restorer = BackupRestorer(stores, clock)

    /**
     * Takes the place of whatever the file had.
     *
     * @param password `null` if anyone can read it. Then it has no keys, because whoever has that of the channel
     *   sees where the animals are.
     */
    public suspend fun save(
        address: String,
        withHistory: Boolean,
        password: String?,
    ): AppResult<Unit> =
        withContext(dispatchers.default) {
            val lines = BackupLines(password)
            collector
                .content(withSecrets = password != null, withHistory)
                .flatMap(lines::write)
                .flatMap { first ->
                    files.write(address) { output ->
                        output.write(first)
                        if (withHistory) {
                            collector.history {
                                DONE.also { _ ->
                                    output.write(lines.write(it))
                                }
                            }
                        } else {
                            DONE
                        }
                    }
                }
        }

    /**
     * Reads all of it without changing anything. Fails with [AppError.PasswordNeeded] if it has a password and
     * there is none.
     */
    public suspend fun open(
        address: String,
        password: String?,
    ): AppResult<OpenBackup> =
        withContext(dispatchers.default) {
            val lines = BackupLines(password)
            var outings = 0
            var positions = 0
            read(address, lines, onContent = { DONE }) { part ->
                outings += part.outings.size
                positions += part.positions.size
                DONE
            }.flatMap { content ->
                stores.channels.read().map { channel ->
                    val replaced = channel?.takeIf { content.secrets.channel.let { new -> new != null && new != it } }
                    OpenBackup(content, knownIn(content), replaced?.name, outings, positions, address, lines)
                }
            }
        }

    private suspend fun knownIn(content: Backup): Int {
        val subjects = stores.animals.subjects.subjects
        val here = subjects.first().map { it.id }
        return content.animals.count { it.id in here }
    }

    /** What is here with the same identity is replaced, and the rest stays. */
    public suspend fun restore(backup: OpenBackup): AppResult<Unit> =
        withContext(dispatchers.default) {
            read(backup.address, backup.lines, restorer::restore, restorer::restore).map { }
        }

    /** Fails if something is missing, repeated or in another order. */
    private suspend fun read(
        address: String,
        lines: BackupLines,
        onContent: suspend (Backup) -> AppResult<Unit>,
        onPart: suspend (HistoryPart) -> AppResult<Unit>,
    ): AppResult<Backup> {
        var content: Backup? = null
        var parts = 0
        var isWhole = false
        return files
            .readLines(address, BackupLines.MAX_LENGTH) { line ->
                when {
                    content == null -> {
                        lines.readContent(line).flatMap {
                            content = it
                            isWhole = !it.hasHistory
                            onContent(it)
                        }
                    }

                    isWhole -> {
                        DAMAGED
                    }

                    else -> {
                        lines.readPart(line).flatMap {
                            parts++
                            isWhole = it.isLast
                            if (it.number == parts) onPart(it) else DAMAGED
                        }
                    }
                }
            }.flatMap { content?.takeIf { isWhole }?.let { AppResult.Ok(it) } ?: DAMAGED }
    }

    private companion object {
        val DONE = AppResult.Ok(Unit)
        val DAMAGED = AppResult.Err(AppError.DocumentUnreadable)
    }
}
