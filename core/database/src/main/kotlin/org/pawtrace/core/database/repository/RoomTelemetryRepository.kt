package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Telemetry
import kotlin.time.Instant

internal class RoomTelemetryRepository(
    private val database: PawTraceDatabase,
) : TelemetryRepository {
    private val dao = database.telemetry()

    override val latest: Flow<Map<NodeNum, Telemetry>> =
        dao.observeLatest().distinctUntilChanged().map { rows ->
            rows.map { it.toModel() }.associateBy { it.nodeNum }
        }

    override fun history(
        num: NodeNum,
        since: Instant,
    ): Flow<List<Telemetry>> =
        dao.observeHistory(num.value, since).distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun add(telemetry: Telemetry): AppResult<Unit> =
        database.write("store telemetry") {
            database.nodes().insertIfNew(Node(telemetry.nodeNum).toEntity())
            dao.insert(telemetry.toEntity())
            DONE
        }
}
