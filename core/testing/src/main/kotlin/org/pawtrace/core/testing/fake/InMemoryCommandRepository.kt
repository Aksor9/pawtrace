package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

public class InMemoryCommandRepository : CommandRepository {
    private val byId = MutableStateFlow(emptyMap<CommandRecordId, CommandRecord>())

    /** What the next writes give, to test that nothing is lost when the storage fails. */
    public var failure: AppResult.Err? = null

    override val unfinished: Flow<List<CommandRecord>> =
        byId.map { all -> all.values.filterNot { it.isFinished }.sortedBy { it.queuedAt } }

    override fun latest(node: NodeNum): Flow<List<CommandRecord>> =
        byId.map { all ->
            all.values
                .filter { it.node == node }
                .groupBy { it.type }
                .values
                .map { same -> same.maxBy { it.queuedAt } }
        }

    override fun lastAnswerAt(
        node: NodeNum,
        type: CommandType,
    ): Flow<Instant?> =
        byId.map { all ->
            all.values
                .filter { it.node == node && it.type == type && it.status == CommandStatus.ANSWERED }
                .mapNotNull { it.finishedAt }
                .maxOrNull()
        }

    override suspend fun save(command: CommandRecord): AppResult<Unit> = failure ?: byId.put(command.id, command)

    override suspend fun find(id: CommandRecordId): AppResult<CommandRecord?> = AppResult.Ok(byId.value[id])

    override suspend fun lastSent(limit: Int): AppResult<List<CommandRecord>> =
        AppResult.Ok(
            byId.value.values
                .filter { it.sentAt != null }
                .sortedByDescending { it.sentAt }
                .take(limit),
        )
}
