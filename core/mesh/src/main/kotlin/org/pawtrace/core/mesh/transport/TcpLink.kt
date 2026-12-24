package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.time.Duration.Companion.seconds

/** A node in the same network as the phone (RF-CON-03). */
internal class TcpLink(
    private val target: GatewayTarget.Tcp,
    private val profile: ProtocolProfile,
    private val io: CoroutineDispatcher,
) : NodeLink {
    private val socket = Socket()
    private val codec = FrameCodec(profile)

    /** The nodes ask for no PIN over TCP. */
    override val isPairing: StateFlow<Boolean> = MutableStateFlow(false)

    override suspend fun open() =
        blocking(LinkFailure.UNREACHABLE) {
            socket.tcpNoDelay = true
            socket.keepAlive = true
            val timeout =
                profile.handshakeInactivitySec.seconds.inWholeMilliseconds
                    .toInt()
            // Its name is resolved here, and that also blocks.
            socket.connect(InetSocketAddress(target.host, target.port), timeout)
        }

    override fun messages(): Flow<ByteArray> =
        flow {
            val buffer = ByteArray(profile.maxFrameBytes)
            while (true) {
                val count = blocking { socket.getInputStream().read(buffer) }
                if (count < 0) throw LinkException(LinkFailure.LOST)
                codec.decode(buffer.copyOf(count)).forEach { emit(it) }
            }
        }

    override suspend fun send(message: ByteArray) = write(codec.encode(message))

    override suspend fun wake(bytes: Int) = write(codec.wakeBytes(bytes))

    override suspend fun close() = withContext(io) { socket.close() }

    private suspend fun write(bytes: ByteArray) = blocking { socket.getOutputStream().write(bytes) }

    /** Closing the socket is the only way to interrupt it, and a frame cut in half is useless anyway. */
    private suspend fun <T> blocking(
        failure: LinkFailure = LinkFailure.LOST,
        action: () -> T,
    ): T =
        withContext(io) {
            try {
                suspendCancellableCoroutine { waiting ->
                    waiting.invokeOnCancellation { socket.close() }
                    waiting.resumeWith(runCatching(action))
                }
            } catch (e: IOException) {
                throw LinkException(failure, cause = e)
            }
        }
}
