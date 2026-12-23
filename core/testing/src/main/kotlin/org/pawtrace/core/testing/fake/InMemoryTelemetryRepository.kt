package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Telemetry
import kotlin.time.Instant

public class InMemoryTelemetryRepository : TelemetryRepository {
    private val reports = MutableStateFlow(emptyList<Telemetry>())

    override val latest: Flow<Map<NodeNum, Telemetry>> =
        reports.map { all -> all.groupBy { it.nodeNum }.mapValues { (_, own) -> own.maxBy { it.rxTime } } }

    override fun history(
        num: NodeNum,
        since: Instant,
    ): Flow<List<Telemetry>> =
        reports.map { all -> all.filter { it.nodeNum == num && it.rxTime >= since }.sortedBy { it.rxTime } }

    override suspend fun add(telemetry: Telemetry): AppResult<Unit> {
        reports.update { it + telemetry }
        return DONE
    }
}
