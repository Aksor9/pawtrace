package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.AdminTarget
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConfigChangeSet
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.testing.contract.MeshGatewayBench
import org.pawtrace.core.testing.contract.MeshGatewayContract
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedMeshGatewayTest {
    private val target = GatewayTarget.Simulated("test")
    private val collar = NodeNum(1001)

    /** Virtual time, so that the clock moves with the delays. */
    private fun TestScope.clock(): Clock {
        val start = Instant.parse("2026-01-01T10:00:00Z")
        return Clock { start + testScheduler.currentTime.milliseconds }
    }

    private fun json(
        disconnections: String = "",
        publicChannels: String = "",
        probability: Double = 1.0,
    ) = """
        {
          "id": "test", "seed": 1,
          "gateway": {
            "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0",
            "disconnections": [$disconnections], "publicChannels": [$publicChannels]
          },
          "user": { "start": [42.6955, 0.8520] },
          "nodes": [ { "nodeNum": 1001, "longName": "Collar A", "positionIntervalSec": 60 } ],
          "commandResponses": {
            "requestPosition": { "delaySec": [5, 5] },
            "writeConfig": { "probability": $probability, "delaySec": [3, 3] }
          }
        }
        """

    private fun TestScope.gateway(json: String = json()) =
        SimulatedMeshGateway(backgroundScope, clock(), ScenarioReader { json })

    private fun TestScope.record(gateway: SimulatedMeshGateway): List<MeshEvent> {
        val events = mutableListOf<MeshEvent>()
        backgroundScope.launch { gateway.events.collect { events += it } }
        runCurrent()
        return events
    }

    private suspend fun SimulatedMeshGateway.connect() = connect(target, DefaultProtocolProfile.value)

    private fun List<MeshEvent>.positions(source: PositionSource) =
        filterIsInstance<MeshEvent.PositionReceived>().map { it.fix }.filter { it.source == source }

    @TestFactory
    fun contract() =
        MeshGatewayContract
            .cases { MeshGatewayBench(gateway(), target) }
            .map { dynamicTest(it.name) { it.run() } }

    @Test
    fun `positions arrive when they are due, and stop after disconnecting`() =
        runTest {
            val gateway = gateway()
            val events = record(gateway)
            gateway.connect()
            advanceTimeBy(5.minutes)
            assertEquals(5, events.positions(PositionSource.SIMULATED).size)
            gateway.disconnect()
            advanceTimeBy(5.minutes)
            assertEquals(5, events.positions(PositionSource.SIMULATED).size)
        }

    @Test
    fun `while the link is down positions are missed, and the last one comes from the node database`() =
        runTest {
            val gateway = gateway(json(disconnections = """{ "atSec": 120, "durationSec": 180 }"""))
            val events = record(gateway)
            gateway.connect()
            advanceTimeBy(121.seconds)
            assertEquals(ConnectionState.Reconnecting(target, attempt = 1), gateway.connectionState.value)
            assertEquals(AppResult.Err(AppError.NotConnected), gateway.requestPosition(collar))
            assertEquals(2, events.positions(PositionSource.SIMULATED).size)
            assertTrue(events.positions(PositionSource.NODEDB).isEmpty())

            advanceTimeBy(180.seconds)
            assertIs<ConnectionState.Ready>(gateway.connectionState.value)
            assertEquals(2, events.positions(PositionSource.SIMULATED).size)
            val remembered = events.positions(PositionSource.NODEDB).single()
            assertTrue(remembered.rxTime - remembered.fixTime in 1.seconds..61.seconds)
        }

    @Test
    fun `a command wakes the simulation up while it waits for the next position`() =
        runTest {
            val gateway = gateway()
            val events = record(gateway)
            gateway.connect()
            val command = assertIs<AppResult.Ok<*>>(gateway.requestPosition(collar)).value
            advanceTimeBy(6.seconds)
            val results = events.filterIsInstance<MeshEvent.CommandResult>()
            assertEquals(listOf(command, command, command), results.map { it.command })
            assertEquals(
                listOf(CommandStatus.SENT, CommandStatus.ACKNOWLEDGED, CommandStatus.ANSWERED),
                results.map { it.status },
            )
        }

    @Test
    fun `the interval of a collar changes when it accepts it`() =
        runTest {
            val gateway = gateway()
            val events = record(gateway)
            gateway.connect()
            val before = testScheduler.currentTime
            val faster = ConfigChangeSet(NodeConfiguration(positionBroadcastSec = 10))
            assertEquals(AppResult.Ok(Unit), gateway.writeConfig(AdminTarget.Remote(collar), faster))
            assertEquals(3_000, testScheduler.currentTime - before)
            val count = events.positions(PositionSource.SIMULATED).size
            advanceTimeBy(61.seconds)
            assertEquals(count + 6, events.positions(PositionSource.SIMULATED).size)
        }

    @Test
    fun `a collar that does not answer is a timeout`() =
        runTest {
            val gateway = gateway(json(probability = 0.0))
            gateway.connect()
            val change = ConfigChangeSet(NodeConfiguration(positionBroadcastSec = 10))
            val result = gateway.writeConfig(AdminTarget.Remote(collar), change)
            assertIs<AppError.Timeout>(assertIs<AppResult.Err>(result).error)
        }

    @Test
    fun `the gateway remembers its configuration`() =
        runTest {
            val gateway = gateway()
            gateway.connect()
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(smartBroadcast = false)))
            val config = assertIs<AppResult.Ok<NodeConfiguration>>(gateway.readLocalConfig()).value
            assertEquals("EU_868" to false, config.region to config.smartBroadcast)
        }

    @Test
    fun `the gateway restarts to use its new configuration, and keeps it`() =
        runTest {
            val gateway = gateway()
            gateway.connect()
            val before = gateway.readLocalConfig().assertOk()
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(positionBroadcastSec = 90)))
            assertIs<ConnectionState.Ready>(gateway.connectionState.value)
            advanceTimeBy(2.seconds)
            assertIs<ConnectionState.Reconnecting>(gateway.connectionState.value)
            advanceTimeBy(15.seconds)
            assertIs<ConnectionState.Ready>(gateway.connectionState.value)
            assertEquals(before.copy(positionBroadcastSec = 90), gateway.readLocalConfig().assertOk())
        }

    @Test
    fun `a private channel is no longer public after the restart`() =
        runTest {
            val gateway = gateway(json(publicChannels = "0, 2"))
            gateway.connect()
            assertEquals(setOf(0, 2), gateway.info.publicChannels)
            val private = NodeChannel("Animals", Secret("abc"), isPublic = false, positionPrecisionBits = 32)
            gateway.writeConfig(AdminTarget.Local, ConfigChangeSet(NodeConfiguration(mainChannel = private)))
            advanceTimeBy(15.seconds)
            assertEquals(setOf(2), gateway.info.publicChannels)
            assertEquals(private, gateway.readLocalConfig().assertOk().mainChannel)
        }

    private val SimulatedMeshGateway.info
        get() = assertIs<ConnectionState.Ready>(connectionState.value).gateway

    @Test
    fun `only simulated gateways and scenarios that exist can be used`() =
        runTest {
            val real = gateway().connect(GatewayTarget.Tcp("meshtastic.local", 4403), DefaultProtocolProfile.value)
            assertEquals(AppResult.Err(AppError.InvalidInput("target")), real)
            val none = SimulatedMeshGateway(backgroundScope, clock(), ScenarioReader { null })
            assertIs<AppError.NotFound>(assertIs<AppResult.Err>(none.connect()).error)
            assertEquals(ConnectionState.Idle, none.connectionState.value)
        }
}

private fun <T> AppResult<T>.assertOk(): T = assertIs<AppResult.Ok<T>>(this).value
