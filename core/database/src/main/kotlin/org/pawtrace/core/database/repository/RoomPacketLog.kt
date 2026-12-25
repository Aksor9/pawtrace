package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketLog
import org.pawtrace.core.domain.diagnostics.PacketRecord

internal class RoomPacketLog(
    private val database: PawTraceDatabase,
) : PacketLog {
    private val dao = database.packetLog()

    override fun latest(
        filter: PacketFilter,
        limit: Int,
    ): Flow<List<PacketRecord>> =
        dao
            .observeLatest(filter.direction, filter.kind, filter.node?.value, limit)
            .distinctUntilChanged()
            .map { rows -> rows.map { it.toModel() } }

    override suspend fun add(
        packet: PacketRecord,
        keep: Int,
    ): AppResult<Unit> =
        database.write("log packet") {
            dao.deleteUntil(dao.insert(packet.toEntity()) - keep)
            DONE
        }
}
