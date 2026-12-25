package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.provisioning.CollarCopy
import org.pawtrace.core.domain.repository.CollarCopyRepository
import org.pawtrace.core.model.NodeNum

internal class RoomCollarCopyRepository(
    private val database: PawTraceDatabase,
) : CollarCopyRepository {
    private val dao = database.collarCopies()

    override val copies: Flow<List<CollarCopy>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun save(copy: CollarCopy): AppResult<Unit> =
        database.write("save copy of a collar") {
            val known = dao.find(copy.node.value)
            if (known == null || copy.savedAt >= known.savedAt) dao.upsert(copy.toEntity())
            DONE
        }

    override suspend fun update(
        node: NodeNum,
        change: (CollarCopy) -> CollarCopy,
    ): AppResult<Unit> =
        database.write("update copy of a collar") {
            dao.find(node.value)?.let { dao.upsert(change(it.toModel()).toEntity()) }
            DONE
        }
}
