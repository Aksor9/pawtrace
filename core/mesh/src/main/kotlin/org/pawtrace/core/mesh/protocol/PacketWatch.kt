package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.onEach
import okio.ByteString
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.ToRadio
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.WireFraming
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import java.io.IOException
import kotlin.time.Instant

/** Tells which packets come and go, and nothing of what they say (RF-DIA-01). */
internal class PacketWatch(
    private val clock: Clock,
) : TransportTap {
    // The diagnostics can miss a packet, but they can never make the connection wait.
    private val seen =
        MutableSharedFlow<PacketRecord>(extraBufferCapacity = WAITING, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val packets: Flow<PacketRecord> = seen.asSharedFlow()

    override fun tap(transport: RadioTransport): RadioTransport =
        object : RadioTransport by transport {
            override suspend fun send(frame: Frame) {
                transport.send(frame)
                frame.read { ToRadio.ADAPTER.decode(it).packet }?.let(::sent)?.let(seen::tryEmit)
            }

            override fun frames(): Flow<Frame> =
                transport.frames().onEach { frame ->
                    frame.read { FromRadio.ADAPTER.decode(it).packet }?.let(::received)?.let(seen::tryEmit)
                }
        }

    private fun sent(packet: MeshPacket) =
        packet.toRecord(PacketDirection.SENT, nodeNumOrNull(packet.from), clock.now(), Reception())

    /** `null` for those that nobody sends. */
    private fun received(packet: MeshPacket): PacketRecord? =
        nodeNumOrNull(packet.from)?.let { sender ->
            val received = ReceivedPacket(packet, sender, isOwn = false, clock.now())
            packet.toRecord(PacketDirection.RECEIVED, sender, received.at, received.reception)
        }

    private companion object {
        /** More than those that a gateway keeps for a phone that comes back. */
        const val WAITING = 256
    }
}

/** What is damaged says nothing here: the engine is who has to complain. */
private fun Frame.read(packetIn: (ByteString) -> MeshPacket?): MeshPacket? =
    try {
        packetIn(bytes.substring(WireFraming.HEADER_SIZE))
    } catch (_: IOException) {
        null
    }

private fun MeshPacket.toRecord(
    direction: PacketDirection,
    source: NodeNum?,
    at: Instant,
    reception: Reception,
) = PacketRecord(
    at,
    direction,
    decoded?.portnum?.kind ?: PacketKind.ENCRYPTED,
    decoded?.portnum?.value,
    source,
    nodeNumOrNull(to),
    (decoded?.payload ?: encrypted)?.size ?: 0,
    reception,
)

private val PortNum.kind: PacketKind
    get() =
        when (this) {
            PortNum.POSITION_APP -> PacketKind.POSITION
            PortNum.NODEINFO_APP -> PacketKind.NODE_INFO
            PortNum.TELEMETRY_APP -> PacketKind.TELEMETRY
            PortNum.TEXT_MESSAGE_APP -> PacketKind.TEXT
            PortNum.ROUTING_APP -> PacketKind.ROUTING
            PortNum.ADMIN_APP -> PacketKind.ADMIN
            else -> PacketKind.OTHER
        }
