package org.pawtrace.core.mesh.transport

/**
 * A node seen from the Bluetooth of the phone. It answers at once, except the operations in [silent], and
 * fails the test if two operations overlap, because Android would lose the second one.
 */
internal class FakeNode : Gatt {
    private lateinit var events: GattEvents
    private var isBusy = false

    val outbox = ArrayDeque<ByteArray>()
    val received = mutableListOf<ByteArray>()
    val calls = mutableListOf<String>()
    val silent = mutableSetOf<GattOperation>()

    /** Codes that the next operations of each kind answer with, instead of success. */
    val failures = mutableMapOf<GattOperation, ArrayDeque<Int>>()
    var accepts = true

    override var isPaired = false
    override var isNode = true

    /** What the user does with the request for the PIN. */
    var onPinRequest: () -> Unit = { finishPairing(isPaired = true) }

    fun connect(events: GattEvents): Gatt {
        this.events = events
        start(GattOperation.CONNECT) { events.onConnection(isConnected = true, status = 0) }
        return this
    }

    fun drop(status: Int) = events.onConnection(isConnected = false, status = status)

    /** The node has something new for the phone. */
    fun publish(vararg messages: ByteArray) {
        outbox += messages
        events.onNews()
    }

    fun answer(
        operation: GattOperation,
        status: Int = 0,
        value: ByteArray = ByteArray(0),
    ) {
        isBusy = false
        events.onReply(operation, GattReply(status, value))
    }

    fun startPairing() = events.onPairing(isPairing = true)

    fun finishPairing(isPaired: Boolean) {
        this.isPaired = isPaired
        events.onPairing(isPairing = false)
    }

    override fun requestMtu() = start(GattOperation.MTU)

    override fun discoverServices() = start(GattOperation.SERVICES)

    override fun subscribe() = start(GattOperation.SUBSCRIBE)

    override fun read() =
        start(GattOperation.READ) {
            answer(GattOperation.READ, value = outbox.removeFirstOrNull() ?: ByteArray(0))
        }

    override fun write(message: ByteArray) =
        start(GattOperation.WRITE) {
            received += message
            answer(GattOperation.WRITE)
        }

    override fun pair(): Boolean {
        calls += "PAIR"
        startPairing()
        onPinRequest()
        return true
    }

    override fun disconnect() {
        calls += "DISCONNECT"
        if (accepts) drop(status = 0)
    }

    override fun close() {
        calls += "CLOSE"
    }

    private fun start(
        operation: GattOperation,
        success: () -> Unit = { answer(operation) },
    ): Boolean {
        check(!isBusy) { "$operation overlaps with another operation" }
        calls += operation.name
        if (!accepts) return false
        val failure = failures[operation]?.removeFirstOrNull()
        when {
            operation in silent -> isBusy = true
            failure != null -> answer(operation, failure)
            else -> success()
        }
        return true
    }
}
