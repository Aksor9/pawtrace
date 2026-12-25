package org.pawtrace.core.domain.provisioning

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.KnownPin
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class NodeSetupTest {
    private val target = GatewayTarget.Simulated("demo")
    private val node = GatewayInfo(NodeNum(7), "2.7.0", hwModel = "TRACKER_T1000_E")
    private val ready = ConnectionState.Ready(target, node)
    private val profile = DefaultProtocolProfile.value
    private val gateway =
        FakeMeshGateway(localConfig = NodeConfiguration(positionBroadcastSec = 900)).apply {
            connectionState.value = ready
        }
    private val wanted = NodeConfiguration(positionBroadcastSec = 60)

    private val secrets = InMemorySecretStore()
    private val pins = nodePins(secrets)

    private fun setupOf(gateway: MeshGateway) = NodeSetup(gateway, JsonHardwareRegistry(), profile, pins)

    private fun TestScope.write(from: MeshGateway = gateway): List<SetupStep> {
        val steps = mutableListOf<SetupStep>()
        backgroundScope.launch { setupOf(from).write(wanted).toList(steps) }
        runCurrent()
        return steps
    }

    private fun checked(step: SetupStep) = assertIs<SetupStep.Checked>(step).snapshot

    @Test
    fun `it reads the node and what its model can do`() =
        runTest {
            val snapshot = setupOf(gateway).read().assertOk()
            assertEquals(node to 900, snapshot.node to snapshot.configuration.positionBroadcastSec)
            assertEquals(true, snapshot.capabilities.hasBuzzer)
        }

    @Test
    fun `without a node there is nothing to read`() =
        runTest {
            gateway.disconnect()
            assertEquals(AppResult.Err(AppError.NotConnected), setupOf(gateway).read())
        }

    @Test
    fun `after a write it waits until the node has restarted`() =
        runTest {
            val steps = write()
            assertEquals(listOf(SetupStep.Writing, SetupStep.Restarting), steps)
            assertEquals(AdminTarget.Local to ConfigChangeSet(wanted), gateway.configChanges.single())

            gateway.connectionState.value = ConnectionState.Reconnecting(target, attempt = 1)
            advanceTimeBy(60.seconds)
            assertEquals(2, steps.size)
            // What the firmware does with a short interval in a public channel (SDD §9.8).
            gateway.localConfig = NodeConfiguration(positionBroadcastSec = 3600)
            gateway.connectionState.value = ready
            runCurrent()
            assertEquals(3600, checked(steps.last()).configuration.positionBroadcastSec)
        }

    @Test
    fun `another node does not count as the same one`() =
        runTest {
            val steps = write()
            gateway.connectionState.value = ConnectionState.Ready(target, node.copy(nodeNum = NodeNum(8)))
            advanceTimeBy(60.seconds)
            assertEquals(SetupStep.Restarting, steps.last())
        }

    @Test
    fun `if the connection does not end, it does not wait for ever`() =
        runTest {
            val steps = write()
            advanceTimeBy(profile.restartWithinSec.seconds)
            assertEquals(SetupStep.Restarting, steps.last())
            runCurrent()
            assertEquals(wanted, checked(steps.last()).configuration)
        }

    @Test
    fun `it says that the write failed, and it can be tried again`() =
        runTest {
            gateway.configFailure = AppError.Timeout("node configuration")
            assertEquals(
                listOf(SetupStep.Writing, SetupStep.NotWritten(AppError.Timeout("node configuration"))),
                write(),
            )
            gateway.configFailure = null
            assertEquals(SetupStep.Restarting, write().last())
        }

    @Test
    fun `a node that does not answer after the write`() =
        runTest {
            val steps = write()
            gateway.configFailure = AppError.Timeout("node configuration")
            advanceTimeBy(profile.restartWithinSec.seconds + 1.seconds)
            assertEquals(SetupStep.Unchecked(AppError.Timeout("node configuration")), steps.last())
            gateway.configFailure = null
            assertEquals(wanted, checked(setupOf(gateway).check()).configuration)
        }

    @Test
    fun `a write that has started ends, although nobody listens`() =
        runTest {
            val slow = SlowGateway(gateway)
            val listener = launch { setupOf(slow).write(wanted).collect {} }
            advanceTimeBy(1.seconds)
            listener.cancel()
            listener.join()
            assertEquals(5.seconds.inWholeMilliseconds, currentTime)
            assertEquals(wanted, gateway.localConfig)
        }

    private class SlowGateway(
        private val gateway: FakeMeshGateway,
    ) : MeshGateway by gateway {
        override suspend fun writeConfig(
            target: AdminTarget,
            changes: ConfigChangeSet,
        ): AppResult<Unit> {
            delay(5.seconds)
            return gateway.writeConfig(target, changes)
        }
    }

    private fun access(pin: String) = BluetoothAccess.fixed(isOn = true, NodePin(pin), profile)

    @Test
    fun `the phone learns the PIN of a node that has its own, and never that of the factory`() =
        runTest {
            gateway.localConfig = NodeConfiguration(bluetooth = access(profile.factoryPin))
            setupOf(gateway).read().assertOk()
            assertEquals(AppResult.Ok(null), pins.read(node.nodeNum))
            gateway.localConfig = NodeConfiguration(bluetooth = access("604218"))
            assertEquals(NodePin("604218"), setupOf(gateway).read().assertOk().ownPin)
            assertEquals(AppResult.Ok(KnownPin(NodePin("604218"))), pins.read(node.nodeNum))
        }

    /** Without it, nobody could connect to the node again. */
    @Test
    fun `a PIN that the phone can not keep is not written`() =
        runTest {
            val values = NodeConfiguration(bluetooth = access("482913"))
            secrets.failure = AppResult.Err(AppError.Storage("full"))
            assertEquals(
                listOf(SetupStep.Writing, SetupStep.NotWritten(AppError.Storage("full"))),
                setupOf(gateway).write(values).toList(),
            )
            assertEquals(emptyList(), gateway.configChanges)
            secrets.failure = null
            backgroundScope.launch { setupOf(gateway).write(values).toList() }
            runCurrent()
            assertEquals(AppResult.Ok(KnownPin(NodePin("482913"))), pins.read(node.nodeNum))
            assertEquals(1, gateway.configChanges.size)
        }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
