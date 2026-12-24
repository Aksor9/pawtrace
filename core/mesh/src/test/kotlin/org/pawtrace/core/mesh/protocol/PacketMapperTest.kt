package org.pawtrace.core.mesh.protocol

import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.pawtrace.core.domain.mesh.IgnoredReason
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.FakeClock
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PacketMapperTest {
    private val now = START + 10.minutes
    private val profile = DefaultProtocolProfile.value
    private val mapper = PacketMapper(GATEWAY.node, channels = mapOf(1 to 42), profile, FakeClock(now))
    private val malformed = listOf(MeshEvent.PacketIgnored(IgnoredReason.MALFORMED))

    private fun packetWith(
        position: Position,
        fill: MeshPacket.Builder.() -> Unit = {},
    ) = heard(COLLAR, PortNum.POSITION_APP, position, fill = fill)

    private fun fixOf(packet: MeshPacket): PositionFix =
        assertIs<MeshEvent.PositionReceived>(mapper.map(packet).single()).fix

    private fun nodeOf(packet: MeshPacket) = assertIs<MeshEvent.NodeUpdated>(mapper.map(packet).first()).node

    @Test
    fun `the time of the GPS wins over that of the packet`() {
        val fix =
            fixOf(
                packetWith(
                    Fixtures.position {
                        timestamp = (START - 1.hours).seconds
                        time = START.seconds
                    },
                ),
            )
        assertEquals(START - 1.hours, fix.fixTime)
        assertEquals(START, fixOf(packetWith(Fixtures.position { time = START.seconds })).fixTime)
    }

    @Test
    fun `a packet that waited in the gateway keeps the time of its reception`() {
        val waited = packetWith(Fixtures.position {}) { rx_time = (now - 40.minutes).seconds }
        assertEquals(now - 40.minutes, fixOf(waited).rxTime)
        assertEquals(now - 40.minutes, fixOf(waited).fixTime)
    }

    @Test
    fun `without a clock in the gateway, or with a wrong one, it is received now`() {
        for (time in listOf(null, 0, (now + 1.hours).seconds)) {
            assertEquals(now, fixOf(packetWith(Fixtures.position {}) { rx_time = time }).rxTime)
        }
    }

    @Test
    fun `the coordinates use the scale of the profile`() {
        val tenTimes = profile.copy(degreesPerUnit = 1e-6)
        val mapped = place(4.2, 0.5).map(tenTimes)
        assertEquals(LatLonE7(420_000_000, 50_000_000), mapped?.position)
        val extremes = LatLonE7(-900_000_000, 1_800_000_000)
        assertEquals(extremes, place(-90.0, 180.0).map(profile)?.position)
        assertEquals(LatLonE7(426_512_347, -5_123_459), place(42.6512347, -0.5123459).map(profile)?.position)
    }

    @Test
    fun `coordinates that do not exist are not a position`() {
        assertEquals(malformed, mapper.map(packetWith(place(91.0, 0.0))))
    }

    @Test
    fun `a position in zero is for ingestion to discard`() {
        assertTrue(fixOf(packetWith(place(0.0, 0.0))).position.isZero)
    }

    @Test
    fun `a request for a position only says that the node is there`() {
        val empty = heard(COLLAR, PortNum.POSITION_APP, null)
        assertEquals(START + 1.minutes, nodeOf(empty).lastHeardAt)
        assertEquals(1, mapper.map(empty).size)
    }

    @Test
    fun `the quality can come in two parts`() {
        val split =
            Fixtures.position {
                HDOP = 300
                VDOP = 400
            }
        assertEquals(5.0, fixOf(packetWith(split)).pdop)
        assertNull(fixOf(packetWith(Fixtures.position {})).pdop)
    }

    @Test
    fun `the hash of the channel is the one of its index`() {
        assertEquals(ChannelRef(1, 42), fixOf(packetWith(Fixtures.position {})).channel)
        assertEquals(ChannelRef(3, null), fixOf(packetWith(Fixtures.position {}) { channel = 3 }).channel)
    }

    @Test
    fun `the hops are unknown if the packet does not say where it started`() {
        fun hops(
            start: Int,
            limit: Int,
            bitfield: Int?,
        ) = fixOf(
            packetWith(Fixtures.position {}) {
                hop_start = start
                hop_limit = limit
                decoded = decoded!!.newBuilder().apply { this.bitfield = bitfield }.build()
            },
        ).reception.hopsAway

        assertEquals(2, hops(start = 5, limit = 3, bitfield = null))
        assertNull(hops(start = 0, limit = 0, bitfield = null))
        assertEquals(0, hops(start = 0, limit = 0, bitfield = 1))
        assertNull(hops(start = 1, limit = 3, bitfield = 1))
    }

    @Test
    fun `a packet from the internet has no signal`() {
        val reception = fixOf(packetWith(Fixtures.position {}) { via_mqtt = true }).reception
        assertEquals(Reception(hopsAway = 1), reception)
    }

    @Test
    fun `the packets of the gateway itself have no signal`() {
        for (sender in listOf(0, GATEWAY)) {
            val own = heard(sender, PortNum.TELEMETRY_APP, telemetry { device_metrics = metrics(101, 4.2f, 12f) })
            val (node, report) = mapper.map(own)
            assertEquals(GATEWAY.node, assertIs<MeshEvent.NodeUpdated>(node).node.num)
            assertNull(node.node.lastRssi)
            val telemetry = assertIs<MeshEvent.TelemetryReceived>(report).telemetry
            assertEquals(100, telemetry.batteryPct)
            assertEquals(12f, telemetry.channelUtilizationPct)
        }
    }

    @Test
    fun `a node of the database says what it knows`() {
        val (event) =
            mapper.map(
                nodeInfo(COLLAR) {
                    user = Fixtures.luna
                    last_heard = (now + 1.hours).seconds
                    hops_away = 2
                },
            )
        val node = assertIs<MeshEvent.NodeUpdated>(event).node
        assertEquals("TRACKER_T1000_E", node.hwModel)
        assertEquals("TRACKER", node.role)
        assertEquals(now, node.lastHeardAt)
        assertEquals(2, node.hopsAway)
        assertEquals(Fixtures.luna.public_key.base64(), node.publicKey?.base64)
    }

    @Test
    fun `an old position without a time can not look new`() {
        val (_, position) = mapper.map(nodeInfo(COLLAR) { position = Fixtures.position {} })
        assertEquals(0, assertIs<MeshEvent.PositionReceived>(position).fix.fixTime.epochSeconds)
    }

    @Test
    fun `numbers that are not a node are ignored`() {
        assertEquals(emptyList(), mapper.map(nodeInfo(0)))
        assertEquals(emptyList(), mapper.map(nodeInfo(-1)))
        assertEquals(malformed, mapper.map(heard(-1, PortNum.TEXT_MESSAGE_APP, null)))
    }

    @Test
    fun `no content breaks it`() {
        val random = Random(3)
        val ports = listOf(PortNum.POSITION_APP, PortNum.TELEMETRY_APP, PortNum.NODEINFO_APP, PortNum.ADMIN_APP)
        repeat(5000) {
            val noise = random.nextBytes(random.nextInt(60)).toByteString()
            val packet =
                heard(COLLAR, ports.random(random), null) {
                    decoded = decoded!!.newBuilder().apply { payload = noise }.build()
                    hop_start = random.nextInt()
                    hop_limit = random.nextInt()
                    rx_time = random.nextInt()
                }
            assertTrue(mapper.map(packet).isNotEmpty())
        }
    }

    @Test
    fun `versions are compared by their numbers`() {
        assertTrue(isOlder("2.4.99.abcdef0", "2.5.0"))
        assertTrue(isOlder("2.5.9", "2.5.14"))
        for (enough in listOf("2.5.0", "2.10.0.abcdef0", "3.0.0", "v2.5.1", "", "unknown")) {
            assertTrue(!isOlder(enough, "2.5.0"), enough)
        }
    }
}
