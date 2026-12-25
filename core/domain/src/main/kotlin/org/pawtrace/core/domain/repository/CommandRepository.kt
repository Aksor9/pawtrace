package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

/** The commands that the app has sent or is going to send. */
public interface CommandRepository {
    /** The ones that have not finished, the oldest one first. */
    public val unfinished: Flow<List<CommandRecord>>

    /** The newest command of each type for a node. */
    public fun latest(node: NodeNum): Flow<List<CommandRecord>>

    /** When the node answered the last time to a command of this type, or `null` if it never did. */
    public fun lastAnswerAt(
        node: NodeNum,
        type: CommandType,
    ): Flow<Instant?>

    /** Creates the command or replaces the one with the same identifier. */
    public suspend fun save(command: CommandRecord): AppResult<Unit>

    public suspend fun find(id: CommandRecordId): AppResult<CommandRecord?>

    /** The last [limit] commands that were sent, the newest one first. */
    public suspend fun lastSent(limit: Int): AppResult<List<CommandRecord>>
}
