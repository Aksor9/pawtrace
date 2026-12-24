package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.ConnectionChoice.Choice
import org.pawtrace.core.model.GatewayTarget

/**
 * Decides when the app is connected, and to which gateway (ADR-005, RF-CON-05).
 *
 * @param choice what the user wants now, which can be another gateway than the default one, or none.
 */
public class ConnectionPolicy(
    private val gateway: MeshGateway,
    choice: ConnectionChoice,
    gateways: GatewayRepository,
    outings: OutingRepository,
    settings: SettingsRepository,
    private val profile: ProtocolProfile,
) {
    private val wanted: Flow<Wanted?> =
        combine(gateways.gateways, choice.current) { saved, choice ->
            choice.among(saved)?.let { Wanted(it.target, (choice as? Choice.Chosen)?.attempt) }
        }.distinctUntilChanged()

    /**
     * Whether the connection has to go on when the user leaves the app: during an outing, or always if the
     * user wants it. Without a gateway there is nothing to keep.
     */
    public val worksInBackground: Flow<Boolean> =
        combine(outings.active, settings.settings, wanted) { outing, current, wanted ->
            wanted != null && (outing != null || current[Defaults.CONN_KEEP_SERVICE_OUTSIDE_OUTINGS])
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
    ) {
        try {
            combine(wanted, worksInBackground, isVisible, isServiceAllowed) { wanted, always, visible, allowed ->
                wanted.takeIf { visible || (always && allowed) }
            }.distinctUntilChanged().collectLatest { now ->
                // It keeps trying by itself, and its state says how it goes.
                if (now == null) gateway.disconnect() else gateway.connect(now.target, profile)
            }
        } finally {
            withContext(NonCancellable) { gateway.disconnect() }
        }
    }

    /** Another [attempt] of the same one starts again. */
    private data class Wanted(
        val target: GatewayTarget,
        val attempt: Int?,
    )
}
