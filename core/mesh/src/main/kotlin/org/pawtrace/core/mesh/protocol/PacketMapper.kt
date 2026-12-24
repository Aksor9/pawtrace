package org.pawtrace.core.mesh.protocol

import com.squareup.wire.Message
import com.squareup.wire.ProtoAdapter
import okio.ByteString
import org.meshtastic.proto.DeviceMetrics
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Position
import org.meshtastic.proto.Telemetry
import org.meshtastic.proto.User
import org.meshtastic.sdk.firmwareSecondsToInstant
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.mesh.IgnoredReason
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.time.Instant
import org.pawtrace.core.model.Telemetry as DeviceTelemetry

private val EPOCH = Instant.fromEpochSeconds(0)
private val MALFORMED = MeshEvent.PacketIgnored(IgnoredReason.MALFORMED)

/**
 * Turns what a gateway sends into events of the domain (SDD §9.4). It does not look for repeated
 * positions or wrong times: ingestion does it, the same for every gateway.
 *
 * @param gateway the connected node, whose own packets can come without a sender.
 * @param channels hash of each channel of the gateway, by its index.
 */
internal class PacketMapper(
    private val gateway: NodeNum,
    private val channels: Map<Int, Int>,
    private val profile: ProtocolProfile,
    private val clock: Clock,
) {
    /** A node of the database of the gateway. */
    fun map(info: NodeInfo): List<MeshEvent> {
        val num = nodeNumOrNull(info.num) ?: return emptyList()
        val node =
            Node(
                num = num,
                lastHeardAt = info.last_heard.firmwareSecondsToInstant()?.coerceAtMost(clock.now()),
                lastSnr = info.snr.takeIf { it != 0f },
                hopsAway = info.hops_away?.takeIf { it >= 0 },
                batteryPct = info.device_metrics?.batteryPct,
            )
        val position = info.position?.takeIf { it.hasPlace }?.map(profile)
        // Its own battery is that of now, and the next report can take a minute.
        val report = info.device_metrics?.takeIf { num == gateway }?.toReport(num, clock.now())
        return listOfNotNull(
            MeshEvent.NodeUpdated(node.with(info.user)),
            report?.let(MeshEvent::TelemetryReceived),
            position?.let { oldPosition(num, it) },
        )
    }

    fun map(packet: MeshPacket): List<MeshEvent> {
        val sender = if (packet.from == 0) gateway else nodeNumOrNull(packet.from) ?: return listOf(MALFORMED)
        val received = ReceivedPacket(packet, sender, isOwn = sender == gateway, now = clock.now())
        return when (packet.decoded?.portnum) {
            PortNum.POSITION_APP -> received.decode(Position.ADAPTER, ::position)

            PortNum.NODEINFO_APP -> received.decode(User.ADAPTER, ::user)

            PortNum.TELEMETRY_APP -> received.decode(Telemetry.ADAPTER, ::telemetry)

            // The engine of the SDK follows the answers to the commands.
            PortNum.ROUTING_APP, PortNum.ADMIN_APP -> listOf(MeshEvent.NodeUpdated(received.node()))

            else -> unused(received)
        }
    }

    private fun <T : Message<T, *>> ReceivedPacket.decode(
        adapter: ProtoAdapter<T>,
        map: (ReceivedPacket, T) -> List<MeshEvent>,
    ): List<MeshEvent> {
        val payload = packet.decoded?.payload ?: ByteString.EMPTY
        // The adapters fail in several ways with bytes that make no sense.
        return runCatching { adapter.decode(payload) }.fold({ map(this, it) }, { listOf(MALFORMED) })
    }

    private fun user(
        received: ReceivedPacket,
        user: User,
    ) = listOf(MeshEvent.NodeUpdated(received.node().with(user)))

    private fun unused(received: ReceivedPacket) =
        listOf(MeshEvent.NodeUpdated(received.node()), MeshEvent.PacketIgnored(IgnoredReason.UNUSED_PORT))

    private fun position(
        received: ReceivedPacket,
        position: Position,
    ): List<MeshEvent> {
        // Without a place it is a request for the position of another node.
        if (!position.hasPlace) return listOf(MeshEvent.NodeUpdated(received.node()))
        val mapped = position.map(profile)
        val event =
            when {
                mapped == null -> MALFORMED
                received.isHistory -> oldPosition(received.sender, mapped)
                else -> MeshEvent.PositionReceived(newPosition(received, mapped))
            }
        return listOf(event)
    }

    private fun newPosition(
        received: ReceivedPacket,
        mapped: MappedPosition,
    ): PositionFix =
        mapped
            .toFix(received.sender, PositionSource.RADIO, fixTime = mapped.fixTime ?: received.at, rxTime = received.at)
            .copy(
                timeApproximate = mapped.fixTime == null,
                reception = received.reception,
                channel = ChannelRef(received.packet.channel, channels[received.packet.channel]),
                packetId =
                    received.packet.id
                        .takeIf { it != 0 }
                        ?.let { it.toUInt().toLong() },
            )

    /**
     * It has no packet ID, because it is not the packet in which the position arrived. Without a time it
     * is useless, and ingestion discards the ones of 1970.
     */
    private fun oldPosition(
        num: NodeNum,
        mapped: MappedPosition,
    ): MeshEvent =
        MeshEvent.PositionReceived(
            mapped.toFix(num, PositionSource.NODEDB, fixTime = mapped.fixTime ?: EPOCH, rxTime = clock.now()),
        )

    private fun telemetry(
        received: ReceivedPacket,
        telemetry: Telemetry,
    ): List<MeshEvent> {
        val metrics = telemetry.device_metrics ?: return unused(received)
        val node = MeshEvent.NodeUpdated(received.node().copy(batteryPct = metrics.batteryPct))
        // The history repeats in each connection the same measurement, which is already stored.
        val report =
            MeshEvent.TelemetryReceived(metrics.toReport(received.sender, received.at)).takeUnless {
                received.isHistory
            }
        return listOfNotNull(node, report)
    }

    private fun DeviceMetrics.toReport(
        num: NodeNum,
        at: Instant,
    ) = DeviceTelemetry(
        nodeNum = num,
        rxTime = at,
        batteryPct = batteryPct,
        voltage = voltage,
        channelUtilizationPct = channel_utilization,
        airUtilTxPct = air_util_tx,
    )
}

private fun MappedPosition.toFix(
    num: NodeNum,
    source: PositionSource,
    fixTime: Instant,
    rxTime: Instant,
) = PositionFix(
    nodeNum = num,
    position = position,
    fixTime = fixTime,
    rxTime = rxTime,
    source = source,
    altitudeM = altitudeM,
    pdop = pdop,
    satellitesInView = satellites,
    precisionBits = precisionBits,
)
