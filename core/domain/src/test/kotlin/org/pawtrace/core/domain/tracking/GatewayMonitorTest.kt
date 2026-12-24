package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import kotlin.test.assertEquals

class GatewayMonitorTest {
    private val mesh = FakeMeshGateway()
    private val telemetry = InMemoryTelemetryRepository()
    private val settings = InMemorySettingsRepository()
    private val monitor = GatewayMonitor(mesh, telemetry, settings)

    private val target = GatewayTarget.Simulated("walk")
    private val ready = ConnectionState.Ready(target, GatewayInfo(NodeNum(9), "2.7.0"))

    private suspend fun report(
        node: Long,
        batteryPct: Int?,
    ) = telemetry.add(Telemetry(NodeNum(node), Samples.START, batteryPct, channelUtilizationPct = 7.5f))

    @Test
    fun `it shows the battery and the channel of the connected node`() =
        runTest {
            mesh.connectionState.value = ready
            report(node = 1, batteryPct = 5)
            assertEquals(GatewayStatus(ready), monitor.status.first(), "The battery of another node")
            report(node = 9, batteryPct = 80)
            assertEquals(GatewayStatus(ready, Battery(80, isLow = false), 7.5f), monitor.status.first())
        }

    @Test
    fun `a low battery depends on the settings`() =
        runTest {
            mesh.connectionState.value = ready
            report(node = 9, batteryPct = 25)
            assertEquals(
                false,
                monitor.status
                    .first()
                    .battery
                    ?.isLow,
            )
            settings.set(Defaults.ALERT_LOW_BATTERY_PCT, 25)
            assertEquals(
                true,
                monitor.status
                    .first()
                    .battery
                    ?.isLow,
            )
        }

    @Test
    fun `without a connection nobody knows how it is now`() =
        runTest {
            report(node = 9, batteryPct = 80)
            val lost = ConnectionState.Reconnecting(target, attempt = 1)
            mesh.connectionState.value = lost
            assertEquals(GatewayStatus(lost), monitor.status.first())
        }
}
