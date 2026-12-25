package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.IntervalRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.ConnectionChoice.Choice
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget

/**
 * Decides when the app is connected, and to which gateway (ADR-005, RF-CON-05).
 *
 * @param choice what the user wants now, which can be another gateway than the default one, or none.
 */
public class ConnectionPolicy(
    private val gateway: MeshGateway,
    private val choice: ConnectionChoice,
    gateways: GatewayRepository,
    private val outings: OutingRepository,
    intervals: IntervalRepository,
    settings: SettingsRepository,
    private val profile: ProtocolProfile,
) {
    private val wanted: Flow<Wanted?> =
        combine(gateways.gateways, choice.current, choice.visit) { saved, choice, visit ->
            if (visit == null) {
                choice.among(saved)?.let { Wanted(it.target, it.id, (choice as? Choice.Chosen)?.attempt) }
            } else {
                Wanted(visit)
            }
        }.distinctUntilChanged()

    /**
     * Whether the connection has to go on when the user leaves the app: during an outing, while a collar is
     * faster than its owner wants it, while the user sets up a node, or always if the user prefers it. Without a
     * gateway there is nothing to keep.
     */
    public val worksInBackground: Flow<Boolean> =
        combine(outings.active, intervals.states, settings.settings, wanted) { outing, collars, current, wanted ->
            val isUseful =
                outing != null ||
                    collars.any { it.needsGateway } ||
                    current[Defaults.CONN_KEEP_SERVICE_OUTSIDE_OUTINGS]
            wanted != null && (isUseful || wanted.isForSetup)
        }.distinctUntilChanged()

    /**
     * Connects and disconnects as things change, until it is cancelled.
     *
     * @param isServiceAllowed false when Android does not let the app work in the background. It could go on
     * for a while, but then it would stop without anyone knowing.
     */
    public suspend fun run(
        isVisible: Flow<Boolean>,
        isServiceAllowed: Flow<Boolean> = flowOf(true),
    ): Unit =
        coroutineScope {
            outings.active
                .first()
                ?.gatewayId
                ?.let(choice::resume)
            launch { rememberGateway() }
            connect(isVisible, isServiceAllowed)
        }

    /** So that the outing goes on with the same one if the process dies. */
    private suspend fun rememberGateway() =
        combine(outings.active, wanted) { outing, wanted ->
            val id = wanted?.id
            if (outing != null && id != null && outing.gatewayId != id) {
                // If it fails, the next process starts with the default one, as without an outing.
                outings.useGateway(outing.id, id)
            }
        }.collect()

    private suspend fun connect(
        isVisible: Flow<Boolean>,
        isServiceAllowed: Flow<Boolean>,
    ) {
        try {
            combine(wanted, worksInBackground, isVisible, isServiceAllowed) { wanted, always, visible, allowed ->
                wanted.takeIf { visible || (always && allowed) }
            }.distinctUntilChanged().collectLatest { now ->
                // It keeps trying by itself, and its state says how it goes.
                if (now == null) gateway.disconnect() else gateway.connect(now.target, profile, now.isForSetup)
            }
        } finally {
            withContext(NonCancellable) { gateway.disconnect() }
        }
    }

    /**
     * @property id `null` for a node that is not a gateway of the user, who is only setting it up.
     * @property attempt another one of the same gateway starts again.
     */
    private data class Wanted(
        val target: GatewayTarget,
        val id: GatewayId? = null,
        val attempt: Int? = null,
    ) {
        val isForSetup: Boolean get() = id == null
    }
}
