package org.pawtrace.core.mesh.transport

/** Bluetooth calls that Android answers later, in [GattEvents]. It loses the ones that overlap. */
internal enum class GattOperation { CONNECT, MTU, SERVICES, SUBSCRIBE, READ, WRITE }

/**
 * What [BleLink] needs from the `BluetoothGatt` of a node. Each function only starts an operation, and
 * returns false if Android does not accept it.
 */
internal interface Gatt {
    val isPaired: Boolean

    /** The device has the service of the profile with its three characteristics. */
    val isNode: Boolean

    fun requestMtu(): Boolean

    fun discoverServices(): Boolean

    /** To the notifications of `FromNum`. */
    fun subscribe(): Boolean

    /** The next message of `FromRadio`. */
    fun read(): Boolean

    /** A message for `ToRadio`. */
    fun write(message: ByteArray): Boolean

    /** Asks the user for the PIN. */
    fun pair(): Boolean

    fun disconnect()

    /** After this there are no more [GattEvents]. */
    fun close()
}

/** They arrive in any thread. */
internal interface GattEvents {
    fun onConnection(
        isConnected: Boolean,
        status: Int,
    )

    fun onReply(
        operation: GattOperation,
        reply: GattReply,
    )

    /** The node has something new to read. */
    fun onNews()

    /** While [isPairing], Android shows the request for the PIN. */
    fun onPairing(isPairing: Boolean)
}

internal class GattReply(
    val status: Int,
    val value: ByteArray = ByteArray(0),
) {
    companion object {
        const val SUCCESS = 0
    }
}
