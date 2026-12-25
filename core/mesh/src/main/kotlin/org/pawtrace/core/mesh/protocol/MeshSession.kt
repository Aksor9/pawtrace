package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.meshtastic.proto.FromRadio
import org.meshtastic.sdk.AutoReconnectConfig
import org.meshtastic.sdk.ConnectionState
import org.meshtastic.sdk.InMemoryStorageProvider
import org.meshtastic.sdk.LogSink
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.RadioSessionEvent
import org.meshtastic.sdk.RadioSessionOverflowException
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.TransportState
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.IgnoredReason
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.mesh.transport.LinkException
import org.pawtrace.core.mesh.transport.LinkFailure
import org.pawtrace.core.mesh.transport.ProfileTransport
import kotlin.coroutines.CoroutineContext
import org.meshtastic.sdk.LogLevel as SdkLevel

/**
 * One connection with a gateway, from the first byte until it is lost (SDD §9.3). The engine of the SDK
 * does the handshake, keeps nothing on disk and never reconnects: another session does it.
 */
internal class MeshSession(
    private val transport: ProfileTransport,
    private val profile: ProtocolProfile,
    private val clock: Clock,
    private val logger: Logger,
    private val taps: List<TransportTap> = emptyList(),
) {
    /** How far the connection has gone. `Connected` means that the handshake has started. */
    val linkState: StateFlow<TransportState> = transport.state

    /**
     * Connects and stays until the connection ends, always with [LinkException].
     *
     * @param onEvent everything that arrives, in order. The whole database of the gateway comes before [onReady].
     * @param onReady from here on, the client can send.
     */
    suspend fun run(
        onEvent: suspend (MeshEvent) -> Unit,
        onReady: suspend (Handshake, RadioClient) -> Unit,
    ): Nothing {
        // Without a parent, because the engine has to be able to close the connection when this is cancelled.
        val engine = SupervisorJob()
        val client = client(currentCoroutineContext().minusKey(Job) + engine)
        try {
            stay(client, onEvent, onReady)
        } catch (e: MeshtasticException) {
            throw reason(e)
        } catch (e: RadioSessionOverflowException) {
            throw reason(e)
        } finally {
            withContext(NonCancellable) {
                client.disconnect()
                transport.disconnect()
                engine.cancel()
            }
        }
    }

    private suspend fun stay(
        client: RadioClient,
        onEvent: suspend (MeshEvent) -> Unit,
        onReady: suspend (Handshake, RadioClient) -> Unit,
    ): Nothing =
        coroutineScope {
            val handshake = CompletableDeferred<Handshake>()
            launch(
                start = CoroutineStart.UNDISPATCHED,
            ) { client.sessionEvents.collect { receive(it, handshake, onEvent) } }
            launch(start = CoroutineStart.UNDISPATCHED) {
                client.fromRadio.mapNotNull(::notReported).collect(onEvent)
            }
            client.connect()
            transport.onHandshakeDone()
            onReady(handshake.await(), client)
            client.connection.first { it != ConnectionState.Connected }
            throw LinkException(LinkFailure.LOST)
        }

    private suspend fun receive(
        event: RadioSessionEvent,
        handshake: CompletableDeferred<Handshake>,
        onEvent: suspend (MeshEvent) -> Unit,
    ) {
        when (event) {
            is RadioSessionEvent.Ready -> {
                val done = Handshake.of(event, profile, clock) ?: throw LinkException(LinkFailure.NOT_A_NODE)
                done.nodes.flatMap(done.mapper::map).forEach { onEvent(it) }
                handshake.complete(done)
            }

            is RadioSessionEvent.Packet -> {
                handshake
                    .await()
                    .mapper
                    .map(event.packet)
                    .forEach { onEvent(it) }
            }

            else -> {
                // The packets already say everything that the app uses.
            }
        }
    }

    /** What the transport saw is closer to the cause than what the engine deduces from it. */
    private fun reason(e: Exception): LinkException =
        transport.failure ?: when (e) {
            is LinkException -> e
            is MeshtasticException.FirmwareTooOld -> LinkException(LinkFailure.FIRMWARE_TOO_OLD)
            is MeshtasticException.HandshakeTimeout -> LinkException(LinkFailure.HANDSHAKE_STALLED, cause = e)
            else -> LinkException(LinkFailure.LOST, cause = e)
        }

    private fun client(context: CoroutineContext): RadioClient =
        RadioClient {
            transport(taps.fold(transport as RadioTransport) { seen, tap -> tap.tap(seen) })
            storage(InMemoryStorageProvider())
            clock(SdkClock(clock))
            logger(SdkLog(logger))
            coroutineContext(context)
            autoReconnect(AutoReconnectConfig.Disabled)
            sessionReceive()
        }
}

/** What the engine does not say: the packets that the gateway could not decrypt, and how its queue is. */
private fun notReported(message: FromRadio): MeshEvent? {
    val isEncrypted = message.packet?.let { it.decoded == null && it.encrypted != null } == true
    return if (isEncrypted) {
        MeshEvent.PacketIgnored(IgnoredReason.ENCRYPTED)
    } else {
        message.queueStatus?.let { MeshEvent.QueueReported(it.free) }
    }
}

private class SdkClock(
    private val clock: Clock,
) : kotlin.time.Clock {
    override fun now() = clock.now()
}

/** Only the problems: the rest of the log of the SDK is about every packet. */
private class SdkLog(
    private val logger: Logger,
) : LogSink {
    override fun log(
        level: SdkLevel,
        tag: String,
        message: String,
        cause: Throwable?,
    ) {
        when (level) {
            SdkLevel.ERROR -> logger.log(LogLevel.ERROR, tag, message, cause)
            SdkLevel.WARN -> logger.log(LogLevel.WARN, tag, message, cause)
            else -> Unit
        }
    }
}
