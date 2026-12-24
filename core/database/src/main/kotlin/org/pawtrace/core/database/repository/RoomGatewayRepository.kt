package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId

internal class RoomGatewayRepository(
    private val database: PawTraceDatabase,
) : GatewayRepository {
    private val dao = database.gateways()

    override val gateways: Flow<List<Gateway>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun save(gateway: Gateway): AppResult<Unit> {
        val row = gateway.toEntity() ?: return AppResult.Err(AppError.InvalidInput("target"))
        return database.write("save gateway") {
            dao.upsert(row)
            if (row.isDefault) dao.setDefault(row.id) else dao.chooseDefault()
            DONE
        }
    }

    override suspend fun forget(id: GatewayId): AppResult<Unit> =
        database.write("forget gateway") {
            dao.delete(id.value).orNotFound("gateway").also { dao.chooseDefault() }
        }
}
