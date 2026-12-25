package org.pawtrace.core.mesh

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.meshtastic.proto.Config
import org.meshtastic.sdk.TransportIdentity
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.mesh.protocol.GATEWAY
import org.pawtrace.core.mesh.protocol.LONG_FAST
import org.pawtrace.core.mesh.protocol.MeshSession
import org.pawtrace.core.mesh.protocol.RecordedNode
import org.pawtrace.core.mesh.protocol.START
import org.pawtrace.core.mesh.protocol.SilentLogger
import org.pawtrace.core.mesh.protocol.configuration
import org.pawtrace.core.mesh.protocol.database
import org.pawtrace.core.mesh.protocol.node
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.LinkFailure
import org.pawtrace.core.mesh.transport.NodeLink
import org.pawtrace.core.mesh.transport.ProfileTransport
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionManagerTest {
    private val target = GatewayTarget.Ble("24:6F:28:AA:BB:CC")
    private val info =
        GatewayInfo(
            GATEWAY.node,
            "2.7.15.567b8ea",
            "LILYGO_TBEAM_S3_CORE",
            publicChannels = setOf(0),
            channelHashes = setOf(8, 51),
            radio = LONG_FAST,
        )
    private val blocker = MutableStateFlow<ConnectionFailure?>(null)

    /** What each attempt finds. The last one repeats. */
    private val links = ArrayDeque<NodeLink>()
    private var attempts = 0
    private val states = mutableListOf<ConnectionState>()

    private fun TestScope.manager(vararg links: NodeLink): ConnectionManager {
        this@ConnectionManagerTest.links += links
        val clock = Clock { START + 2.minutes + currentTime.milliseconds }
        val settings = InMemorySettingsRepository()
        val manager = ConnectionManager(backgroundScope, { blocker }, settings, SilentLogger) { _: MeshEvent -> }
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { manager.state.collect(states::add) }
        return manager.also {
            sessions = {
                MeshSession(
                    transport(),
                    DefaultProtocolProfile.value,
                    clock,
                    SilentLogger,
                )
            }
        }
    }

    private lateinit var sessions: () -> MeshSession

    private fun transport() =
        ProfileTransport(
            TransportIdentity("ble:test"),
            linkDropsOnRestartCommands = true,
            DefaultProtocolProfile.value,
        ) {
            attempts++
            if (links.size > 1) links.removeFirst() else links.first()
        }

    private suspend fun ConnectionManager.connect() = connect(target, open = sessions)

    private fun node(region: Config.LoRaConfig.RegionCode = Config.LoRaConfig.RegionCode.EU_868) =
        RecordedNode(listOf(configuration(loraRegion = region), database()))

    @Test
    fun `the user sees each step`() =
        runTest {
            val manager = manager(node())
            assertEquals(AppResult.Ok(info), manager.connect())
            assertNotNull(manager.client)
            runCurrent()
            manager.disconnect()
            runCurrent()
            assertNull(manager.client)
            assertEquals(ConnectionState.Idle, manager.state.value)
            val steps = listOf("Idle", "Connecting", "Handshaking", "Ready", "Disconnecting", "Idle")
            assertEquals(steps, states.map { it::class.simpleName })
        }

    @Test
    fun `while the user writes the PIN it says so`() =
        runTest {
            val pin = MutableStateFlow(false)
            val manager = manager(PinNode(node(), pin))
            val connecting = async { manager.connect() }
            runCurrent()
            pin.value = true
            runCurrent()
            assertEquals(ConnectionState.Bonding(target), manager.state.value)
            pin.value = false
            assertEquals(AppResult.Ok(info), connecting.await())
        }

    @Test
    fun `out of range it tells and keeps trying until the gateway is back`() =
        runTest {
            val far = BrokenLink(LinkFailure.UNREACHABLE)
            val manager = manager(far, far, far, node())
            assertEquals(AppResult.Err(AppError.GatewayUnreachable), manager.connect())
            assertEquals(ConnectionState.Reconnecting(target, attempt = 1), manager.state.value)
            manager.state.first { it is ConnectionState.Ready }
            assertEquals(4, attempts)
            val counts = states.filterIsInstance<ConnectionState.Reconnecting>().map { it.attempt }
            assertEquals(listOf(1, 2, 3), counts)
            // Around 1, 2 and 4 s of waiting.
            assertTrue(currentTime in 5600..8400, "It took $currentTime ms")
        }

    @Test
    fun `it comes back by itself when the link is lost`() =
        runTest {
            val first = node()
            val manager = manager(first, node())
            manager.connect()
            first.hangUp(LinkException(LinkFailure.LOST, status = 8))
            manager.state.first { it is ConnectionState.Reconnecting }
            assertNull(manager.client)
            manager.state.first { it is ConnectionState.Ready }
            assertEquals(2, attempts)
        }

    @Test
    fun `there is no limit of attempts`() =
        runTest {
            val manager = manager(BrokenLink(LinkFailure.UNREACHABLE))
            manager.connect()
            advanceTimeBy(60.minutes)
            assertTrue(attempts > 150, "Only $attempts")
            assertIs<ConnectionState.Active>(manager.state.value)
        }

    @Test
    fun `a wrong PIN is not tried again until the user does`() =
        runTest {
            val manager = manager(BrokenLink(LinkFailure.PAIRING_REJECTED), node())
            assertEquals(AppResult.Err(AppError.WrongPin), manager.connect())
            advanceTimeBy(10.minutes)
            assertEquals(ConnectionState.Failed(ConnectionFailure.WRONG_PIN), manager.state.value)
            assertEquals(1, attempts)
            assertEquals(AppResult.Ok(info), manager.connect())
        }

    @Test
    fun `each problem has its own error`() =
        runTest {
            val expected =
                mapOf(
                    LinkFailure.PAIRING_OUTDATED to AppError.PairingOutdated,
                    LinkFailure.NOT_A_NODE to AppError.NotAGateway,
                    LinkFailure.FIRMWARE_TOO_OLD to AppError.FirmwareTooOld,
                    LinkFailure.TIMEOUT to AppError.GatewayUnreachable,
                    LinkFailure.HANDSHAKE_STALLED to AppError.Timeout("handshake"),
                )
            for ((failure, error) in expected) {
                links.clear()
                val manager = manager(BrokenLink(failure))
                assertEquals(AppResult.Err(error), manager.connect())
                manager.disconnect()
                assertEquals(ConnectionState.Idle, manager.state.value)
            }
        }

    @Test
    fun `without Bluetooth it does not even try, and it connects when it is back`() =
        runTest {
            blocker.value = ConnectionFailure.BLUETOOTH_OFF
            val manager = manager(node())
            assertEquals(AppResult.Err(AppError.BluetoothOff), manager.connect())
            assertEquals(ConnectionState.Failed(ConnectionFailure.BLUETOOTH_OFF), manager.state.value)
            assertEquals(0, attempts)
            blocker.value = null
            manager.state.first { it is ConnectionState.Ready }
        }

    @Test
    fun `turning Bluetooth off ends the connection until it is on`() =
        runTest {
            val manager = manager(node(), node())
            manager.connect()
            blocker.value = ConnectionFailure.BLUETOOTH_OFF
            manager.state.first { it is ConnectionState.Failed }
            assertNull(manager.client)
            advanceTimeBy(10.minutes)
            assertEquals(1, attempts)
            blocker.value = null
            manager.state.first { it is ConnectionState.Ready }
            assertEquals(2, attempts)
        }

    @Test
    fun `a gateway without a region is connected but not ready`() =
        runTest {
            val manager = manager(node(Config.LoRaConfig.RegionCode.UNSET))
            assertEquals(AppResult.Err(AppError.RegionNotSet), manager.connect())
            val problems = setOf(GatewayProblem.REGION_NOT_SET)
            // Without a region, nobody knows for how long it may talk.
            val gateway = info.copy(radio = LONG_FAST.copy(dutyCycle = null))
            assertEquals(ConnectionState.Incompatible(target, gateway, problems), manager.state.value)
            advanceTimeBy(1.minutes)
            assertEquals(1, attempts)
            manager.disconnect()
            assertEquals(ConnectionState.Idle, manager.state.value)
        }

    @Test
    fun `disconnecting answers to who was still waiting`() =
        runTest {
            val manager = manager(SlowLink())
            val connecting = async { manager.connect() }
            runCurrent()
            manager.disconnect()
            assertEquals(AppResult.Err(AppError.NotConnected), connecting.await())
            assertEquals(ConnectionState.Idle, manager.state.value)
        }

    @Test
    fun `disconnecting while it waits for the next attempt ends the attempts`() =
        runTest {
            val manager = manager(BrokenLink(LinkFailure.UNREACHABLE))
            manager.connect()
            manager.disconnect()
            advanceTimeBy(10.minutes)
            assertEquals(1, attempts)
            assertEquals(ConnectionState.Idle, manager.state.value)
        }

    @Test
    fun `another connection replaces the one that there was`() =
        runTest {
            val manager = manager(SlowLink(), node())
            val first = async { manager.connect() }
            runCurrent()
            assertEquals(AppResult.Ok(info), manager.connect())
            assertEquals(AppResult.Err(AppError.NotConnected), first.await())
        }

    /** It never opens. */
    private open class BrokenLink(
        private val failure: LinkFailure,
    ) : NodeLink {
        override val isPairing = MutableStateFlow(false)

        override suspend fun open(): Unit = throw LinkException(failure)

        override fun messages(): Flow<ByteArray> = error("It never opens")

        override suspend fun send(message: ByteArray) = error("It never opens")

        override suspend fun close() = Unit
    }

    private class SlowLink : BrokenLink(LinkFailure.TIMEOUT) {
        override suspend fun open() = delay(10.seconds)
    }

    private class PinNode(
        node: NodeLink,
        override val isPairing: MutableStateFlow<Boolean>,
    ) : NodeLink by node {
        override suspend fun open() {
            isPairing.first { it }
            isPairing.first { !it }
        }
    }
}
