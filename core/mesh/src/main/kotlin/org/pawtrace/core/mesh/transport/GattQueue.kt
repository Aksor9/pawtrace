package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/**
 * One Bluetooth operation at a time, in order and with a [timeout] each (SDD §9.2).
 *
 * After a timeout nobody knows what the Bluetooth stack is doing, so the queue fails for good and the
 * connection has to be closed. The time that the user takes to write the PIN does not count.
 */
internal class GattQueue(
    private val timeout: Duration,
    private val isPairing: StateFlow<Boolean>,
) {
    private class Pending(
        val operation: GattOperation,
    ) {
        val reply = CompletableDeferred<GattReply>()
    }

    private val turn = Mutex()

    @Volatile
    private var pending: Pending? = null

    @Volatile
    private var failure: LinkException? = null

    /** [start] says if Android accepted the operation. */
    suspend fun run(
        operation: GattOperation,
        start: () -> Boolean,
    ): GattReply =
        turn.withLock {
            // Whoever asked for it gave up, but Android is still busy with it.
            pending?.let { waitFor(it) }
            val next = Pending(operation)
            pending = next
            failure?.let { throw it }
            begin(start)
            waitFor(next)
        }

    private fun begin(start: () -> Boolean) {
        try {
            if (!start()) fail(LinkException(LinkFailure.LOST))
        } catch (e: LinkException) {
            fail(e)
        } catch (e: SecurityException) {
            fail(LinkException(LinkFailure.PERMISSION_REVOKED, cause = e))
        }
    }

    fun reply(
        operation: GattOperation,
        reply: GattReply,
    ) {
        pending?.takeIf { it.operation == operation }?.reply?.complete(reply)
    }

    /** Ends the current operation and all the next ones with the first [cause] that arrives. */
    fun fail(cause: LinkException): LinkException {
        val first = failure ?: cause
        failure = first
        pending?.reply?.completeExceptionally(first)
        return first
    }

    private suspend fun waitFor(current: Pending): GattReply {
        while (true) {
            withTimeoutOrNull(timeout) { current.reply.await() }?.let {
                pending = null
                return it
            }
            if (!isPairing.value) throw fail(LinkException(LinkFailure.TIMEOUT))
            isPairing.first { !it }
        }
    }
}
