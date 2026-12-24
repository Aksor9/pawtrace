package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.TelemetryRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Telemetry

/**
 * How the gateway is (RF-CON-11). What it says about itself is only there while it is connected, because
 * otherwise nobody knows how it is now.
 */
public data class GatewayStatus(
    public val connection: ConnectionState,
    public val battery: Battery? = null,
    /** How much of the time the radio channel is busy, with the packets of everyone. */
    public val channelUtilizationPct: Float? = null,
)

public class GatewayMonitor(
    gateway: MeshGateway,
    telemetry: TelemetryRepository,
    settings: SettingsRepository,
) {
    public val status: Flow<GatewayStatus> =
        combine(gateway.connectionState, telemetry.latest, settings.settings) { connection, latest, current ->
            val report = (connection as? ConnectionState.Ready)?.let { latest[it.gateway.nodeNum] }
            GatewayStatus(
                connection = connection,
                battery = report?.battery(current[Defaults.ALERT_LOW_BATTERY_PCT]),
                channelUtilizationPct = report?.channelUtilizationPct,
            )
        }.distinctUntilChanged()

    private fun Telemetry.battery(lowPct: Int) = batteryPct?.let { Battery(it, isLow = it <= lowPct) }
}
