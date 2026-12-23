package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Telemetry
import kotlin.time.Instant

/** Battery and channel use reported by the nodes. */
public interface TelemetryRepository {
    /** The last report of each node. */
    public val latest: Flow<Map<NodeNum, Telemetry>>

    /** Reports of a node from [since] on, oldest first. */
    public fun history(
        num: NodeNum,
        since: Instant,
    ): Flow<List<Telemetry>>

    public suspend fun add(telemetry: Telemetry): AppResult<Unit>
}
