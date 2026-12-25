package org.pawtrace.core.mesh.protocol

import com.squareup.wire.Message
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.Data
import org.meshtastic.proto.DeviceMetadata
import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.HardwareModel
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.MeshPacket.TransportMechanism
import org.meshtastic.proto.MyNodeInfo
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioSettings
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// Messages as a node writes them, to build captures without hardware.

internal const val GATEWAY = 0x0A0B0C01
internal const val COLLAR = 0x7C5A1101
internal const val NEIGHBOUR = 0xF0F0F0F0.toInt()
internal const val CONFIG_DONE = 69420
internal const val NODES_DONE = 69421

internal val START = Instant.parse("2026-07-04T09:00:00Z")

internal val Int.node: NodeNum
    get() = NodeNum(toUInt().toLong())

internal val Instant.seconds: Int
    get() = epochSeconds.toInt()

internal fun fromRadio(fill: FromRadio.Builder.() -> Unit): FromRadio = FromRadio.Builder().apply(fill).build()

internal fun user(
    name: String,
    model: HardwareModel,
    userRole: Config.DeviceConfig.Role = Config.DeviceConfig.Role.CLIENT,
): User =
    User
        .Builder()
        .apply {
            long_name = name
            short_name = name.take(4)
            hw_model = model
            role = userRole
            // Each node has its own, and it is public.
            public_key = ByteArray(32) { (name.hashCode() + it).toByte() }.toByteString()
        }.build()

internal fun place(
    lat: Double,
    lon: Double,
    fill: Position.Builder.() -> Unit = {},
): Position =
    Position
        .Builder()
        .apply {
            latitude_i = Math.round(lat * 1e7).toInt()
            longitude_i = Math.round(lon * 1e7).toInt()
            fill()
        }.build()

internal fun metrics(
    battery: Int,
    volts: Float,
    channelUse: Float? = null,
): DeviceMetrics =
    DeviceMetrics
        .Builder()
        .apply {
            battery_level = battery
            voltage = volts
            channel_utilization = channelUse
            air_util_tx = channelUse?.div(4)
        }.build()

internal fun telemetry(fill: Telemetry.Builder.() -> Unit): Telemetry = Telemetry.Builder().apply(fill).build()

internal fun nodeInfo(
    number: Int,
    fill: NodeInfo.Builder.() -> Unit = {},
): NodeInfo =
    NodeInfo
        .Builder()
        .apply {
            num = number
            fill()
        }.build()

/** A packet that the gateway heard at [receivedAt] with a good signal, after one hop. */
internal fun heard(
    sender: Int,
    port: PortNum,
    content: Message<*, *>?,
    receivedAt: Instant = START + 1.minutes,
    fill: MeshPacket.Builder.() -> Unit = {},
): MeshPacket =
    MeshPacket
        .Builder()
        .apply {
            from = sender
            to = -1
            id = nextId++
            channel = 1
            rx_time = receivedAt.seconds
            rx_snr = 6.25f
            rx_rssi = -97
            hop_start = 3
            hop_limit = 2
            transport_mechanism = TransportMechanism.TRANSPORT_LORA
            decoded =
                Data
                    .Builder()
                    .apply {
                        portnum = port
                        payload = content?.encodeByteString() ?: ByteString.EMPTY
                    }.build()
            fill()
        }.build()

private var nextId = 1000

/** What the node of [configuration] says about the mesh. */
internal val LONG_FAST = RadioSettings(bandwidthKhz = 250.0, spreadingFactor = 11, codingRate = 5, dutyCycle = 0.1)

/** The first answer of a node, without the channel keys of anybody. */
internal fun configuration(
    firmware: String = "2.7.15.567b8ea",
    loraRegion: Config.LoRaConfig.RegionCode = Config.LoRaConfig.RegionCode.EU_868,
): List<FromRadio> =
    listOf(
        fromRadio { my_info = MyNodeInfo.Builder().apply { my_node_num = GATEWAY }.build() },
        fromRadio {
            metadata =
                DeviceMetadata
                    .Builder()
                    .apply {
                        firmware_version = firmware
                        hw_model = HardwareModel.LILYGO_TBEAM_S3_CORE
                    }.build()
        },
        fromRadio { channel = channelOf(0, "", ByteString.of(1), Channel.Role.PRIMARY) },
        fromRadio { channel = channelOf(1, "Pack", "this is a key of the tests only!".encodeUtf8()) },
        fromRadio {
            val lora =
                Config.LoRaConfig
                    .Builder()
                    .apply {
                        use_preset = true
                        region = loraRegion
                    }.build()
            config = Config.Builder().apply { this.lora = lora }.build()
        },
        fromRadio { config_complete_id = CONFIG_DONE },
    )

internal fun channelOf(
    number: Int,
    label: String,
    key: ByteString,
    kind: Channel.Role = Channel.Role.SECONDARY,
): Channel {
    val content =
        ChannelSettings
            .Builder()
            .apply {
                name = label
                psk = key
            }.build()
    return Channel
        .Builder()
        .apply {
            index = number
            settings = content
            role = kind
        }.build()
}

internal fun database(vararg nodes: NodeInfo): List<FromRadio> =
    nodes.map { fromRadio { node_info = it } } + fromRadio { config_complete_id = NODES_DONE }
