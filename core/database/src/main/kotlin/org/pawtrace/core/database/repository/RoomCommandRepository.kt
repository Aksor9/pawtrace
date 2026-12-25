package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandRecordId
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.repository.CommandRepository
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

internal class RoomCommandRepository(
    private val database: PawTraceDatabase,
) : CommandRepository {
    private val dao = database.commands()

    override val unfinished: Flow<List<CommandRecord>> =
        dao.observeUnfinished().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override fun latest(node: NodeNum): Flow<List<CommandRecord>> =
        dao.observeLatest(node.value).distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override fun lastAnswerAt(
        node: NodeNum,
        type: CommandType,
    ): Flow<Instant?> = dao.observeLastAnswer(node.value, type).distinctUntilChanged()

    override suspend fun save(command: CommandRecord): AppResult<Unit> =
        database.write("store command") {
            dao.upsert(command.toEntity())
            DONE
        }

    override suspend fun find(id: CommandRecordId): AppResult<CommandRecord?> =
        guarded("read command") { AppResult.Ok(dao.find(id.value)?.toModel()) }

    override suspend fun lastSent(limit: Int): AppResult<List<CommandRecord>> =
        guarded("read commands") { AppResult.Ok(dao.lastSent(limit).map { it.toModel() }) }
}
