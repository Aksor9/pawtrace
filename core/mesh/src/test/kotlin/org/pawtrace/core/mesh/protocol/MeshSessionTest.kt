package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.ByteString
import org.junit.Test
import org.meshtastic.proto.Channel
import org.meshtastic.proto.Config
import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.HardwareModel
import org.meshtastic.sdk.ConnectionState
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.TransportState
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.IgnoredReason
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.LinkFailure
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.PublicKey
import kotlin.io.encoding.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class MeshSessionTest {
    private val events = mutableListOf<MeshEvent>()
    private val ready = CompletableDeferred<Pair<Handshake, RadioClient>>()

    private inline fun <reified T : MeshEvent> received() = events.filterIsInstance<T>()

    /** Runs a session with [node], and ends with the reason why it did. */
    private fun TestScope.connect(
        node: RecordedNode,
        profile: ProtocolProfile = DefaultProtocolProfile.value,
        session: MeshSession = session(node, profile),
    ): Deferred<LinkException> =
        backgroundScope.async {
            try {
                session.run({ events += it }, { handshake, client -> ready.complete(handshake to client) })
            } catch (e: LinkException) {
                e
            }
        }

    /** The clock moves together with the delays. */
    private fun TestScope.session(
        node: RecordedNode,
        profile: ProtocolProfile = DefaultProtocolProfile.value,
    ) = MeshSession(
        node.transport(profile),
        profile,
        Clock { START + 2.minutes + currentTime.milliseconds },
        SilentLogger,
    )

    @Test
    fun `a capture of a walk`() =
        runTest {
            connect(RecordedNode(Capture.fixture("walk-2.7").parts))
            val (handshake) = ready.await()
            runCurrent()

            val key = PublicKey(Base64.encode(ByteArray(32) { (it + 36).toByte() }))
            assertEquals(
                GatewayInfo(
                    GATEWAY.node,
                    "2.7.15.567b8ea",
                    "LILYGO_TBEAM_S3_CORE",
                    publicChannels = setOf(0),
                    channelHashes = setOf(8, 51),
                    radio = LONG_FAST,
                    contact = NodeContact(GATEWAY.node, NodeName("Gateway", "Gate"), key),
                ),
                handshake.gateway,
            )
            assertEquals(emptySet(), handshake.problems)

            val (old, full, bare) = received<MeshEvent.PositionReceived>().map { it.fix }
            assertEquals(PositionSource.NODEDB, old.source)
            assertEquals(START - 3.hours, old.fixTime)
            assertEquals(LatLonE7(426_500_000, 5_100_000), old.position)

            assertEquals(PositionSource.RADIO, full.source)
            assertEquals(Fixtures.HOME, full.position)
            assertEquals(START + 55.seconds, full.fixTime)
            assertEquals(START + 1.minutes, full.rxTime)
            assertEquals(1834, full.altitudeM)
            assertEquals(1.45, full.pdop)
            assertEquals(11, full.satellitesInView)
            assertEquals(6.25f, full.reception.snr)
            assertEquals(-97, full.reception.rssi)
            assertEquals(1, full.reception.hopsAway)
            assertEquals(1, full.channel?.index)
            assertEquals(0x9ABCDEF0, full.packetId)

            assertTrue(bare.timeApproximate)
            assertEquals(bare.rxTime, bare.fixTime)
            assertNull(
                bare.altitudeM ?: bare.pdop ?: bare.satellitesInView ?: bare.precisionBits ?: bare.reception.hopsAway,
            )

            val names = received<MeshEvent.NodeUpdated>().mapNotNull { it.node.longName }.distinct()
            assertEquals(listOf("Gateway", "Luna"), names)
            val batteries =
                received<MeshEvent.TelemetryReceived>().map {
                    it.telemetry.nodeNum to
                        it.telemetry.batteryPct
                }
            assertEquals(listOf(GATEWAY.node to 100, COLLAR.node to 63), batteries)
            val ignored = received<MeshEvent.PacketIgnored>().map { it.reason }.groupingBy { it }.eachCount()
            // The text message and the temperature.
            assertEquals(mapOf(IgnoredReason.UNUSED_PORT to 2, IgnoredReason.ENCRYPTED to 1), ignored)
        }

    @Test
    fun `the history of the firmware is not taken for new positions`() =
        runTest {
            connect(RecordedNode(Capture.fixture("history-2.8").parts))
            ready.await()
            runCurrent()
            val (old, new) = received<MeshEvent.PositionReceived>().map { it.fix }
            assertEquals(PositionSource.NODEDB, old.source)
            assertEquals(START - 3.hours, old.fixTime)
            assertNull(old.packetId)
            assertEquals(PositionSource.RADIO, new.source)
            assertEquals(START + 55.seconds, new.fixTime)

            // The battery of the history is already known, and is not a new measurement.
            assertEquals(emptyList(), received<MeshEvent.TelemetryReceived>())
            val heardAt =
                received<MeshEvent.NodeUpdated>()
                    .filter {
                        it.node.num == COLLAR.node
                    }.map { it.node.lastHeardAt }
            assertEquals(setOf(START - 2.hours), heardAt.toSet())
        }

    @Test
    fun `the database arrives before the connection is ready`() =
        runTest {
            val capture = listOf(configuration(), database(nodeInfo(COLLAR) { user = Fixtures.luna }))
            val before = CompletableDeferred<List<MeshEvent>>()
            val session = session(RecordedNode(capture))
            backgroundScope.async { session.run({ events += it }, { _, _ -> before.complete(events.toList()) }) }
            assertEquals("Luna", assertIs<MeshEvent.NodeUpdated>(before.await().single()).node.longName)
        }

    @Test
    fun `a slow handshake with 500 nodes is not a failure`() =
        runTest {
            val nodes = Array(500) { nodeInfo(COLLAR + it) { user = user("Node $it", HardwareModel.HELTEC_V3) } }
            val ended = connect(RecordedNode(listOf(configuration(), database(*nodes)), pace = 300.milliseconds))
            ready.await()
            assertTrue(currentTime > 150.seconds.inWholeMilliseconds, "It took $currentTime ms")
            assertEquals(500, received<MeshEvent.NodeUpdated>().size)
            assertFalse(ended.isCompleted)
        }

    @Test
    fun `a handshake that stops is a failure`() =
        runTest {
            val nodes = listOf(fromRadio { node_info = nodeInfo(COLLAR) })
            val ended = connect(RecordedNode(listOf(configuration(), nodes)))
            assertEquals(LinkFailure.HANDSHAKE_STALLED, ended.await().failure)
            assertEquals(15.seconds.inWholeMilliseconds, currentTime / 1000 * 1000)
            assertFalse(ready.isCompleted)
        }

    @Test
    fun `it says what the gateway needs before it can work`() =
        runTest {
            val unset = configuration(firmware = "2.4.3.91d6612", loraRegion = Config.LoRaConfig.RegionCode.UNSET)
            connect(RecordedNode(listOf(unset, database())))
            assertEquals(
                setOf(GatewayProblem.REGION_NOT_SET, GatewayProblem.FIRMWARE_TOO_OLD),
                ready.await().first.problems,
            )
        }

    @Test
    fun `the gateway says if it has a GPS that goes with the user`() {
        fun position(fill: Config.PositionConfig.Builder.() -> Unit) =
            fromRadio {
                val position =
                    Config.PositionConfig
                        .Builder()
                        .apply(fill)
                        .build()
                config = Config.Builder().apply { this.position = position }.build()
            }
        val gps = Config.PositionConfig.GpsMode.ENABLED
        val expected =
            listOf(
                position { gps_mode = gps } to true,
                position { gps_mode = Config.PositionConfig.GpsMode.NOT_PRESENT } to false,
                // Someone wrote where it is.
                position {
                    gps_mode = gps
                    fixed_position = true
                } to false,
            )
        for ((config, hasGps) in expected) {
            runTest {
                val node = RecordedNode(listOf(listOf(config) + configuration(), database()))
                val found = CompletableDeferred<Handshake>()
                val session = session(node)
                backgroundScope.async { session.run({}, { handshake, _ -> found.complete(handshake) }) }
                assertEquals(hasGps, found.await().gateway.hasGps)
            }
        }
    }

    @Test
    fun `the gateway says its battery when it connects`() =
        runTest {
            val charge = DeviceMetrics.Builder().apply { battery_level = 71 }.build()
            val nodes = listOf(GATEWAY, COLLAR).map { nodeInfo(it) { device_metrics = charge } }
            connect(RecordedNode(listOf(configuration(), database(*nodes.toTypedArray()))))
            ready.await()
            // That of the collar can be hours old.
            val report = received<MeshEvent.TelemetryReceived>().single().telemetry
            assertEquals(GATEWAY.node to 71, report.nodeNum to report.batteryPct)
        }

    @Test
    fun `a firmware that is newer than the tested ones works, with a warning`() =
        runTest {
            val profile = DefaultProtocolProfile.value.copy(lastTestedFirmware = "2.7.14")
            connect(RecordedNode(listOf(configuration(firmware = "2.7.15.567b8ea"), database())), profile)
            val handshake = ready.await().first
            assertEquals(emptySet(), handshake.problems)
            assertTrue(handshake.gateway.isFirmwareUntested)
        }

    @Test
    fun `without a main channel the gateway hears nobody`() =
        runTest {
            val unused = fromRadio { channel = channelOf(0, "", ByteString.EMPTY, Channel.Role.DISABLED) }
            val messages = configuration().map { if (it.channel?.role == Channel.Role.PRIMARY) unused else it }
            connect(RecordedNode(listOf(messages, database())))
            assertEquals(setOf(GatewayProblem.NO_CHANNEL), ready.await().first.problems)
        }

    @Test
    fun `the minimum firmware is that of the profile`() =
        runTest {
            val profile = DefaultProtocolProfile.value.copy(minFirmware = "2.8.0")
            connect(RecordedNode(listOf(configuration(), database())), profile)
            assertEquals(setOf(GatewayProblem.FIRMWARE_TOO_OLD), ready.await().first.problems)
        }

    @Test
    fun `a firmware that the engine refuses has its own reason`() =
        runTest {
            val ended = connect(RecordedNode(listOf(configuration(firmware = "2.2.0.9f6584b"), database())))
            assertEquals(LinkFailure.FIRMWARE_TOO_OLD, ended.await().failure)
        }

    @Test
    fun `losing the node ends the session with the reason`() =
        runTest {
            val node = RecordedNode(listOf(configuration(), database()))
            val session = session(node)
            val ended = connect(node, session = session)
            ready.await()
            assertEquals(TransportState.Connected, session.linkState.value)
            node.hangUp(LinkException(LinkFailure.LOST, status = 8))
            assertEquals(8, ended.await().status)
            assertEquals(
                ConnectionState.Disconnected,
                ready
                    .await()
                    .second.connection.value,
            )
        }

    @Test
    fun `cancelling closes the connection`() =
        runTest {
            val node = RecordedNode(listOf(configuration(), database()))
            val session = session(node)
            val ended = connect(node, session = session)
            ready.await()
            ended.cancelAndJoin()
            assertEquals(TransportState.Disconnected, session.linkState.value)
        }
}
