package org.pawtrace.core.meshsimulator

import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Telemetry
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the gateway tells the phone about itself. It goes with the user, and needs no radio to say it. */
internal class GatewayReports(
    private val gateway: SimulatedGateway,
    private val userTrack: Track,
    private val agenda: Agenda,
    private val instantOf: (Duration) -> Instant,
) {
    private val num = NodeNum(gateway.nodeNum)

    fun start() {
        gateway.battery?.let { battery -> every(gateway.telemetryIntervalSec.seconds) { telemetry(battery, it) } }
        gateway.positionIntervalSec?.let { every(it.seconds, event = ::position) }
    }

    private fun every(
        interval: Duration,
        at: Duration = Duration.ZERO,
        event: (Duration) -> MeshEvent,
    ) {
        agenda.add(at) {
            every(interval, at + interval, event)
            listOf(Happening.Received(event(at)))
        }
    }

    private fun telemetry(
        battery: SimulatedBattery,
        at: Duration,
    ) = MeshEvent.TelemetryReceived(
        Telemetry(
            nodeNum = num,
            rxTime = instantOf(at),
            batteryPct = battery.pctAt(at).roundToInt(),
            channelUtilizationPct = gateway.channelUtilizationPct.toFloat(),
        ),
    )

    private fun position(at: Duration) =
        MeshEvent.PositionReceived(
            PositionFix(
                nodeNum = num,
                position = userTrack.positionAt(at),
                fixTime = instantOf(at),
                rxTime = instantOf(at),
                source = PositionSource.SIMULATED,
                pdop = DOP,
            ),
        )

    private companion object {
        const val DOP = 1.5
    }
}
