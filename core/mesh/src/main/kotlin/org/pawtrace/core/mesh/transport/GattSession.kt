package org.pawtrace.core.mesh.transport

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

/** The node wants the messages encrypted: authentication, authorization, encryption, and one of Android's own. */
private val NEEDS_PAIRING = setOf(5, 8, 15, 137)

/** The connection ended because the keys do not match: authentication failure, missing key, wrong signature. */
private val WRONG_KEYS = setOf(5, 6, 61)

/**
 * One connection of Bluetooth LE: runs its operations, pairs when the node asks for it and says why it ended.
 * [connect] opens the GATT, or throws [LinkException] if it can not.
 */
internal class GattSession(
    private val timeout: Duration,
    private val connect: (GattEvents) -> Gatt,
) : GattEvents {
    private val mutablePairing = MutableStateFlow(false)
    private val queue = GattQueue(timeout, mutablePairing)
    private val disconnected = CompletableDeferred<Unit>()

    /** Many notifications can arrive while a message is read, and one round of reads serves them all. */
    private val mutableNews = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var opened: Gatt? = null

    @Volatile
    private var isConnected = false

    @Volatile
    private var pairingFailed = false

    val isPairing: StateFlow<Boolean> = mutablePairing.asStateFlow()

    /** There is something to read. It ends with the connection. */
    val news: ReceiveChannel<Unit> = mutableNews

    val gatt: Gatt
        get() = opened ?: throw LinkException(LinkFailure.LOST)

    suspend fun open() {
        run(GattOperation.CONNECT) {
            opened = connect(this@GattSession)
            true
        }
    }

    /** Runs one operation, and pairs with the node first if it asks for it. */
    suspend fun run(
        operation: GattOperation,
        start: () -> Boolean,
    ): ByteArray {
        val wasPaired = opened?.isPaired == true
        var reply = runOnce(operation, start)
        if (reply.status in NEEDS_PAIRING) {
            if (wasPaired) throw LinkException(LinkFailure.PAIRING_OUTDATED, reply.status)
            pair()
            reply = runOnce(operation, start)
        }
        if (reply.status != GattReply.SUCCESS) throw LinkException(LinkFailure.LOST, reply.status)
        return reply.value
    }

    suspend fun close() {
        end(LinkException(LinkFailure.LOST))
        val closing = opened ?: return
        opened = null
        closing.disconnect()
        // Without waiting, some phones keep the connection open and the node does not accept another one.
        if (isConnected) withTimeoutOrNull(timeout) { disconnected.await() }
        closing.close()
    }

    override fun onConnection(
        isConnected: Boolean,
        status: Int,
    ) {
        if (isConnected && status == GattReply.SUCCESS) {
            this.isConnected = true
            queue.reply(GattOperation.CONNECT, GattReply(status))
        } else {
            end(LinkException(whyItEnded(status), status))
            this.isConnected = false
            disconnected.complete(Unit)
        }
    }

    override fun onReply(
        operation: GattOperation,
        reply: GattReply,
    ) = queue.reply(operation, reply)

    override fun onNews() {
        mutableNews.trySend(Unit)
    }

    override fun onPairing(isPairing: Boolean) {
        if (mutablePairing.value && !isPairing) pairingFailed = opened?.isPaired == false
        mutablePairing.value = isPairing
    }

    private suspend fun runOnce(
        operation: GattOperation,
        start: () -> Boolean,
    ): GattReply =
        try {
            queue.run(operation, start)
        } catch (e: LinkException) {
            end(e)
            throw e
        }

    /** Android often asks for the PIN by itself, and then it only has to wait. */
    private suspend fun pair() {
        val node = gatt
        if (!node.isPaired && !mutablePairing.value && !pairingFailed) {
            mutablePairing.value = true
            if (!node.pair()) mutablePairing.value = false
        }
        mutablePairing.first { !it }
        if (!node.isPaired) throw LinkException(LinkFailure.PAIRING_REJECTED)
    }

    private fun whyItEnded(status: Int): LinkFailure =
        when {
            pairingFailed || mutablePairing.value -> LinkFailure.PAIRING_REJECTED
            status in WRONG_KEYS && opened?.isPaired == true -> LinkFailure.PAIRING_OUTDATED
            isConnected -> LinkFailure.LOST
            else -> LinkFailure.UNREACHABLE
        }

    private fun end(cause: LinkException) {
        mutableNews.close(queue.fail(cause))
        mutablePairing.value = false
    }
}
