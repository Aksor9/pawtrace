package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.model.NodeNum

internal class RoomIntervalRepository(
    private val database: PawTraceDatabase,
) : IntervalRepository {
    private val dao = database.intervalStates()

    override val states: Flow<List<IntervalState>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun find(node: NodeNum): AppResult<IntervalState?> =
        guarded("read intervals") { AppResult.Ok(dao.find(node.value)?.toModel()) }

    override suspend fun save(state: IntervalState): AppResult<Unit> =
        database.write("store intervals") {
            dao.upsert(state.toEntity())
            DONE
        }

    override suspend fun forget(node: NodeNum): AppResult<Unit> =
        database.write("forget intervals") {
            dao.delete(node.value)
            DONE
        }
}
