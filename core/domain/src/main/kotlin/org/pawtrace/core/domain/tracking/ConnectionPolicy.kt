package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.domain.repository.GatewayRepository
import org.pawtrace.core.domain.repository.OutingRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget

/** Decides when the app is connected, and to which gateway (ADR-005, RF-CON-05). */
public class ConnectionPolicy(
    private val gateway: MeshGateway,
    gateways: GatewayRepository,
    outings: OutingRepository,
    settings: SettingsRepository,
    private val profile: ProtocolProfile,
) {
    private val default: Flow<GatewayTarget?> = gateways.gateways.map { all -> all.find { it.isDefault }?.target }

    /**
     * Whether the connection has to go on when the user leaves the app: during an outing, or always if the
     * user wants it. Without a gateway there is nothing to keep.
     */
    public val worksInBackground: Flow<Boolean> =
        combine(outings.active, settings.settings, default) { outing, current, target ->
            target != null && (outing != null || current[Defaults.CONN_KEEP_SERVICE_OUTSIDE_OUTINGS])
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
            combine(default, worksInBackground, isVisible, isServiceAllowed) { target, always, visible, allowed ->
                target.takeIf { visible || (always && allowed) }
            }.distinctUntilChanged().collectLatest { target ->
                // It keeps trying by itself, and its state says how it goes.
                if (target == null) gateway.disconnect() else gateway.connect(target, profile)
            }
        } finally {
            withContext(NonCancellable) { gateway.disconnect() }
        }
    }
}
