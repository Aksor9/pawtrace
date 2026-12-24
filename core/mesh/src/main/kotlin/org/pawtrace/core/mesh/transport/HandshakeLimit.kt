package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.pawtrace.core.domain.protocol.ProtocolProfile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * How long a handshake can take (SDD §9.6, REV-07): with hundreds of nodes it is slow, so what counts is
 * the time without any message, with a maximum in total.
 */
internal class HandshakeLimit(
    profile: ProtocolProfile,
) {
    private val inactivity: Duration = profile.handshakeInactivitySec.seconds
    private val total: Duration = profile.handshakeMaxSec.seconds

    /** The same [messages], failing with [LinkFailure.HANDSHAKE_STALLED] unless [handshake] completes in time. */
    fun <T> watch(
        messages: Flow<T>,
        handshake: Job,
    ): Flow<T> =
        channelFlow {
            val activity = Channel<Unit>(Channel.CONFLATED)
            val watchdog =
                launch {
                    withTimeoutOrNull(total) { waitUntilQuiet(activity) }
                    throw LinkException(LinkFailure.HANDSHAKE_STALLED)
                }
            launch {
                handshake.join()
                watchdog.cancel()
            }
            messages.collect {
                activity.trySend(Unit)
                send(it)
            }
        }

    private suspend fun waitUntilQuiet(activity: ReceiveChannel<Unit>) {
        do {
            val message = withTimeoutOrNull(inactivity) { activity.receive() }
        } while (message != null)
    }
}
