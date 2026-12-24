package org.pawtrace.core.mesh.protocol

import okio.ByteString.Companion.encodeUtf8
import org.meshtastic.proto.Config
import org.meshtastic.proto.EnvironmentMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Routing
import org.pawtrace.core.model.LatLonE7
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What the captures without hardware contain. `FixturesTest` checks that the files say the same. */
internal object Fixtures {
    val HOME = LatLonE7(426_512_345, 5_123_456)

    private val gateway = user("Gateway", HardwareModel.LILYGO_TBEAM_S3_CORE)
    val luna = user("Luna", HardwareModel.TRACKER_T1000_E, Config.DeviceConfig.Role.TRACKER)

    private val nodes =
        database(
            nodeInfo(GATEWAY) {
                user = gateway
                device_metrics = metrics(battery = 101, volts = 4.2f)
            },
            nodeInfo(COLLAR) {
                user = luna
                position = place(42.65, 0.51) { time = (START - 3.hours).seconds }
                last_heard = (START - 2.hours).seconds
                snr = -4.5f
                hops_away = 1
                device_metrics = metrics(battery = 64, volts = 3.9f)
            },
            // The gateway heard it, but it does not know who it is yet.
            nodeInfo(NEIGHBOUR) { last_heard = (START - 5.minutes).seconds },
        )

    /** A T1000-E with the flags of the tracker template, through a T-Beam Supreme with the firmware 2.7. */
    val walk: List<FromRadio> =
        configuration() + nodes +
            listOf(
                heard(
                    COLLAR,
                    PortNum.POSITION_APP,
                    place(42.6512345, 0.5123456) {
                        time = (START + 58.seconds).seconds
                        timestamp = (START + 55.seconds).seconds
                        altitude = 1834
                        PDOP = 145
                        sats_in_view = 11
                        precision_bits = 32
                    },
                ) { id = 0x9ABCDEF0.toInt() },
                heard(
                    COLLAR,
                    PortNum.TELEMETRY_APP,
                    telemetry { device_metrics = metrics(63, 3.88f, channelUse = 2f) },
                ),
                heard(COLLAR, PortNum.NODEINFO_APP, luna),
                // The factory settings of a collar send no quality and no time of the GPS.
                heard(COLLAR, PortNum.POSITION_APP, place(42.652, 0.513) { time = 0 }) {
                    id = 0x12
                    hop_start = 0
                    hop_limit = 0
                },
                heard(NEIGHBOUR, PortNum.TEXT_MESSAGE_APP, null) {
                    channel = 0
                    decoded = decoded!!.newBuilder().apply { payload = "Good morning".encodeUtf8() }.build()
                },
                heard(NEIGHBOUR, PortNum.UNKNOWN_APP, null) {
                    channel = 77
                    decoded = null
                    encrypted = "somebody else's".encodeUtf8()
                },
                heard(COLLAR, PortNum.ROUTING_APP, Routing.Builder().build()),
                heard(
                    COLLAR,
                    PortNum.TELEMETRY_APP,
                    telemetry {
                        environment_metrics = EnvironmentMetrics.Builder().apply { temperature = 31f }.build()
                    },
                ),
            ).map(::received)

    /** The firmware 2.8 repeats the last packets of each node after the handshake, and then comes a new one. */
    val history: List<FromRadio> =
        configuration(firmware = "2.8.1.0a1b2c3") +
            database(
                nodeInfo(GATEWAY) { user = gateway },
                nodeInfo(COLLAR) {
                    user = luna
                    last_heard = (START - 2.hours).seconds
                },
            ) +
            listOf(
                repeated(PortNum.POSITION_APP, place(42.65, 0.51) { time = (START - 3.hours).seconds }),
                repeated(PortNum.TELEMETRY_APP, telemetry { device_metrics = metrics(64, 3.9f) }),
                heard(
                    COLLAR,
                    PortNum.POSITION_APP,
                    place(42.6512345, 0.5123456) { timestamp = (START + 55.seconds).seconds },
                ) { id = 0x21 },
            ).map(::received)

    private fun repeated(
        port: PortNum,
        content: com.squareup.wire.Message<*, *>,
    ): MeshPacket =
        heard(COLLAR, port, content, receivedAt = START - 2.hours) {
            rx_rssi = null
            rx_snr = 0f
        }

    private fun received(packet: MeshPacket) = fromRadio { this.packet = packet }

    /** Only the position of a message, for the tests of one packet. */
    fun position(fill: Position.Builder.() -> Unit) = place(42.6512345, 0.5123456, fill)
}
