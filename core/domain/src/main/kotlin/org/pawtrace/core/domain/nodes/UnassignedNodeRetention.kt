package org.pawtrace.core.domain.nodes

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Forgets the nodes of other people, and where they were, `retention.unassignedNodesHours` after they were
 * last heard (SDD §15.3).
 */
public class UnassignedNodeRetention(
    private val nodes: NodeRepository,
    private val gateways: GatewayRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    /** Works now and every hour, which is the unit of the setting, until it is cancelled. */
    public suspend fun run() {
        settings.settings
            .map { it[Defaults.RETENTION_UNASSIGNED_NODES_HOURS].hours }
            .distinctUntilChanged()
            .collectLatest { age ->
                while (currentCoroutineContext().isActive) {
                    // If it fails there is nothing that the user can do, and it tries again later.
                    forget(age)
                    delay(1.hours)
                }
            }
    }

    /** The gateways that the user has saved are theirs, even if no animal wears them. */
    internal suspend fun forget(age: Duration): AppResult<Unit> {
        val own = gateways.gateways.first().mapNotNull { it.nodeNum }
        return nodes.forgetUnassigned(clock.now() - age, own.toSet())
    }
}
