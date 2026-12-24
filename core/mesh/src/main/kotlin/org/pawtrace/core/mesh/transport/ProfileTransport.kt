package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.toByteString
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.TransportState
import org.meshtastic.sdk.WireFraming
import org.pawtrace.core.domain.protocol.ProtocolProfile

/**
 * Connects the engine of the Meshtastic SDK with a [NodeLink] (ADR-001). The frames of the SDK always have
 * the header of Meshtastic, and here it is removed: each link adds the one of the protocol profile, if it
 * needs any.
 *
 * It never tries again. Whatever fails, the link is closed first, and who asked for the connection decides
 * when to try again.
 */
internal class ProfileTransport(
    override val identity: TransportIdentity,
    override val linkDropsOnRestartCommands: Boolean,
    profile: ProtocolProfile,
    private val newLink: () -> NodeLink,
) : RadioTransport {
    private val limit = HandshakeLimit(profile)
    private val mutableState = MutableStateFlow<TransportState>(TransportState.Disconnected)

    /** Of the current link. */
    @Volatile
    private var handshake = CompletableDeferred<Unit>()

    @Volatile
    private var link: NodeLink? = null

    override val state: StateFlow<TransportState> = mutableState.asStateFlow()

    /** Why the last connection failed. The [state] forgets it when the engine of the SDK cleans up. */
    @Volatile
    var failure: LinkException? = null
        private set

    override suspend fun connect() {
        disconnect()
        val opening = newLink()
        link = opening
        handshake = CompletableDeferred()
        failure = null
        mutableState.value = TransportState.Connecting
        try {
            opening.openShowingPairing()
            mutableState.value = TransportState.Connected
        } catch (e: CancellationException) {
            end(opening, TransportState.Disconnected)
            throw e
        } catch (e: LinkException) {
            fail(opening, e)
            throw e
        }
    }

    private suspend fun NodeLink.openShowingPairing() =
        coroutineScope {
            val pairing =
                launch {
                    isPairing.collect {
                        mutableState.value = if (it) TransportState.Bonding else TransportState.Connecting
                    }
                }
            open()
            pairing.cancel()
        }

    override suspend fun disconnect() = end(link, TransportState.Disconnected)

    override suspend fun send(frame: Frame) {
        val open = link ?: throw LinkException(LinkFailure.LOST)
        val bytes = frame.bytes.toByteArray()
        try {
            if (bytes.isMessage()) {
                open.send(bytes.copyOfRange(WireFraming.HEADER_SIZE, bytes.size))
            } else {
                open.wake(bytes.size)
            }
        } catch (e: LinkException) {
            fail(open, e)
            throw e
        }
    }

    override fun frames(): Flow<Frame> =
        flow {
            val open = link ?: throw LinkException(LinkFailure.LOST)
            val messages =
                limit.watch(open.messages(), handshake).catch { cause ->
                    if (cause is LinkException) fail(open, cause)
                    throw cause
                }
            messages.map(::toFrame).collect(::emit)
        }

    /** The time limits of the handshake no longer count for this connection. */
    fun onHandshakeDone() {
        handshake.complete(Unit)
    }

    /**
     * Whoever ends a link first decides the [state]: when it is closed on purpose, whatever was using it
     * fails too, and that is not an error.
     */
    private suspend fun end(
        ending: NodeLink?,
        state: TransportState,
    ) {
        val isFirst = link === ending
        if (isFirst) link = null
        withContext(NonCancellable) { ending?.close() }
        if (isFirst) mutableState.value = state
    }

    private suspend fun fail(
        failed: NodeLink,
        cause: LinkException,
    ) {
        if (link === failed) failure = cause
        end(failed, TransportState.Error(cause, cause.failure.isRecoverable))
    }

    /** The only frames that are not a message are the bytes that wake up the node: the start byte, repeated. */
    private fun ByteArray.isMessage() = size > WireFraming.HEADER_SIZE && this[1] == WireFraming.MAGIC_1

    private fun toFrame(message: ByteArray): Frame {
        val length = byteArrayOf((message.size ushr Byte.SIZE_BITS).toByte(), message.size.toByte())
        return Frame((byteArrayOf(WireFraming.MAGIC_0, WireFraming.MAGIC_1) + length + message).toByteString())
    }
}
