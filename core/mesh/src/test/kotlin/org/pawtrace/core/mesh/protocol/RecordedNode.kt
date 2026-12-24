package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.ToRadio
import org.meshtastic.sdk.TransportIdentity
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.NodeLink
import org.pawtrace.core.mesh.transport.ProfileTransport
import kotlin.time.Duration

/**
 * A node that answers the two requests of the handshake with the parts of [capture], and then sends the
 * rest. It takes [pace] for each message.
 */
internal class RecordedNode(
    capture: List<List<FromRadio>>,
    private val pace: Duration = Duration.ZERO,
    private val answer: (MeshPacket) -> List<FromRadio> = { emptyList() },
) : NodeLink {
    private val configuration = capture[0]
    private val database = capture[1]
    private val rest = capture.getOrElse(2) { emptyList() }
    private val outbox = Channel<FromRadio>(Channel.UNLIMITED)

    /** Packets that the app sent to the mesh. */
    val packets = mutableListOf<MeshPacket>()
    override val isPairing = MutableStateFlow(false)

    /** The transport of the app, with this node on the other side. */
    fun transport(profile: ProtocolProfile = DefaultProtocolProfile.value) =
        ProfileTransport(TransportIdentity("ble:test"), linkDropsOnRestartCommands = true, profile) { this }

    override suspend fun open() = Unit

    override fun messages(): Flow<ByteArray> =
        flow {
            while (true) {
                val next = outbox.receive()
                delay(pace)
                emit(FromRadio.ADAPTER.encode(next))
            }
        }

    override suspend fun send(message: ByteArray) {
        val request = ToRadio.ADAPTER.decode(message)
        when (request.want_config_id) {
            CONFIG_DONE -> configuration.forEach(::publish)
            NODES_DONE -> (database + rest).forEach(::publish)
        }
        request.packet?.let {
            packets += it
            answer(it).forEach(::publish)
        }
    }

    fun publish(message: FromRadio) {
        outbox.trySend(message)
    }

    fun hangUp(cause: LinkException) {
        outbox.close(cause)
    }

    override suspend fun close() = Unit
}
