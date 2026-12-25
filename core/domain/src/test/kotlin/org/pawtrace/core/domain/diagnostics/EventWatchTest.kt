package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class EventWatchTest {
    private val mesh = FakeMeshGateway()
    private val outings = InMemoryOutingRepository(InMemoryPositionRepository())
    private val written = mutableListOf<String>()
    private val logger =
        MaskingLogger(SecretMasker()) {
            if (it.level >=
                LogLevel.INFO
            ) {
                written += "${it.tag}: ${it.message}"
            }
        }
    private val home = GatewayTarget.Tcp("192.168.1.7", 4403)

    private fun TestScope.watch() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { EventWatch(mesh, outings, logger).run() }
        written.clear()
    }

    @Test
    fun `it says how the connection goes, but not with whom`() =
        runTest {
            watch()
            val gateway = GatewayInfo(NodeNum(1), "2.7.11")
            listOf(
                ConnectionState.Scanning,
                ConnectionState.Connecting(home),
                ConnectionState.Connecting(home, failures = 1),
                ConnectionState.Bonding(home),
                ConnectionState.Handshaking(home),
                ConnectionState.Incompatible(home, gateway, setOf(GatewayProblem.REGION_NOT_SET)),
                ConnectionState.SettingUp(home, gateway),
                ConnectionState.Ready(home, gateway),
                ConnectionState.Reconnecting(home, attempt = 3),
                ConnectionState.Disconnecting,
                ConnectionState.Failed(ConnectionFailure.WRONG_PIN),
                ConnectionState.Idle,
            ).forEach { mesh.connectionState.value = it }
            assertEquals(
                listOf(
                    "Scanning",
                    "Connecting",
                    "Pairing",
                    "Handshake",
                    "Incompatible: REGION_NOT_SET",
                    "Setting up",
                    "Ready, firmware 2.7.11",
                    "Waiting to reconnect, attempt 3",
                    "Disconnecting",
                    "Failed: WRONG_PIN",
                    "Idle",
                ).map { "connection: $it" },
                written,
            )
        }

    @Test
    fun `it says what happens to the orders and to the outings`() =
        runTest {
            watch()
            val order = CommandHandle(CommandId(4), NodeNum(0xA1B2C3D4))
            mesh.events.emit(MeshEvent.CommandResult(order, CommandStatus.SENT))
            mesh.events.emit(MeshEvent.CommandResult(order, CommandStatus.FAILED, AppError.NotConnected))
            outings.start(Outing(OutingId("home"), "From home", Samples.START))
            outings.finish(OutingId("home"), Samples.START)
            assertEquals(
                listOf(
                    "command: 4 to !a1b2c3d4: SENT",
                    "command: 4 to !a1b2c3d4: FAILED (${AppError.NotConnected.code})",
                    "outing: In progress",
                    "outing: None",
                ),
                written,
            )
        }
}
