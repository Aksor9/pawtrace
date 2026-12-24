package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.repository.OutingRepository
import kotlin.time.Instant

/**
 * Writes down the part of an outing in which the app was not running (REV-19). Call [run] once when the
 * process starts: an outing that is already active means that the last process died in the middle of it.
 */
public class GapRecorder(
    private val outings: OutingRepository,
    private val nodes: NodeRepository,
    private val gateway: MeshGateway,
    private val clock: Clock,
) {
    /** @param lastExit when the last process ended, if Android knows it. */
    public suspend fun run(lastExit: Instant?) {
        val outing = outings.active.first() ?: return
        val lastHeard = nodes.nodes.first().mapNotNull { it.lastHeardAt }
        // The app was alive in all of these moments, so the gap starts after the last one.
        val alive = (lastHeard + listOfNotNull(outing.startedAt, lastExit)).filter { it <= clock.now() }
        outings.openGap(outing.id, alive.maxOrNull() ?: clock.now())
        gateway.connectionState.first { it is ConnectionState.Ready }
        outings.closeGap(outing.id, clock.now())
    }
}
