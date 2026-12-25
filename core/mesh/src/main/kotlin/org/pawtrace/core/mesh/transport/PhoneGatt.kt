package org.pawtrace.core.mesh.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattConnectionSettings
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.ProtocolProfile
import java.util.UUID

private const val TAG = "PhoneGatt"

/** The descriptor that turns notifications on. This number is of Bluetooth itself, not of Meshtastic. */
private const val CLIENT_CONFIGURATION = 0x2902L

/**
 * The `BluetoothGatt` of Android, with the characteristics of the protocol profile. [PhoneBluetooth] checks
 * the permission first, and [GattQueue] handles losing it later.
 */
@SuppressLint("MissingPermission")
internal class PhoneGatt(
    private val context: Context,
    private val device: BluetoothDevice,
    private val profile: ProtocolProfile,
    private val events: GattEvents,
    private val logger: Logger,
    pin: NodePin?,
) : Gatt {
    private val pairing = PairingReceiver(device, events, pin)
    private val gatt = device.open(context, Callback())

    init {
        pairing.register(context)
    }

    private fun characteristic(uuid: String): BluetoothGattCharacteristic? =
        gatt?.getService(UUID.fromString(profile.bleServiceUuid))?.getCharacteristic(UUID.fromString(uuid))

    private fun turnsNotificationsOn(descriptor: BluetoothGattDescriptor) =
        descriptor.uuid.mostSignificantBits ushr Int.SIZE_BITS == CLIENT_CONFIGURATION

    override val isPaired: Boolean
        get() = device.bondState == BluetoothDevice.BOND_BONDED

    override val isNode: Boolean
        get() =
            listOf(profile.bleToRadioUuid, profile.bleFromRadioUuid, profile.bleFromNumUuid)
                .all { characteristic(it) != null }

    override fun requestMtu(): Boolean = gatt?.requestMtu(profile.bleMtu) == true

    override fun discoverServices(): Boolean = gatt?.discoverServices() == true

    override fun subscribe(): Boolean {
        val news = characteristic(profile.bleFromNumUuid)
        val switch = news?.descriptors?.firstOrNull(::turnsNotificationsOn)
        return switch != null &&
            gatt?.setCharacteristicNotification(news, true) == true &&
            gatt.turnOn(switch)
    }

    override fun read(): Boolean =
        characteristic(profile.bleFromRadioUuid)?.let { gatt?.readCharacteristic(it) } == true

    override fun write(message: ByteArray): Boolean =
        characteristic(profile.bleToRadioUuid)?.let { gatt?.send(it, message) } == true

    override fun pair(): Boolean = device.createBond()

    override fun disconnect() {
        gatt?.disconnect()
    }

    override fun close() {
        pairing.unregister(context)
        gatt?.close()
    }

    private inner class Callback : BluetoothGattCallback() {
        override fun onConnectionStateChange(
            gatt: BluetoothGatt,
            status: Int,
            newState: Int,
        ) = events.onConnection(isConnected = newState == BluetoothGatt.STATE_CONNECTED, status = status)

        override fun onMtuChanged(
            gatt: BluetoothGatt,
            mtu: Int,
            status: Int,
        ) {
            logger.log(LogLevel.INFO, TAG, "MTU $mtu (status $status)")
            // The connection works with any MTU.
            events.onReply(GattOperation.MTU, GattReply(GattReply.SUCCESS))
        }

        override fun onServicesDiscovered(
            gatt: BluetoothGatt,
            status: Int,
        ) = events.onReply(GattOperation.SERVICES, GattReply(status))

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) = events.onReply(GattOperation.SUBSCRIBE, GattReply(status))

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) = events.onReply(GattOperation.WRITE, GattReply(status))

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) = events.onReply(GattOperation.READ, GattReply(status, value))

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) = events.onNews()

        @Deprecated("Only called before Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) = events.onReply(GattOperation.READ, GattReply(status, characteristic.value?.copyOf() ?: ByteArray(0)))

        @Deprecated("Only called before Android 13")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) = events.onNews()
    }
}

/** Never with `autoConnect`, which can take minutes: the app decides when to try again. */
@SuppressLint("MissingPermission")
private fun BluetoothDevice.open(
    context: Context,
    callback: BluetoothGattCallback,
): BluetoothGatt? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
        val settings =
            BluetoothGattConnectionSettings
                .Builder()
                .setTransport(BluetoothDevice.TRANSPORT_LE)
                .setAutoConnectEnabled(false)
                .setAutomaticMtuEnabled(false)
                .build()
        connectGatt(settings, Runnable::run, callback)
    } else {
        @Suppress("DEPRECATION")
        connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
    }

@SuppressLint("MissingPermission")
private fun BluetoothGatt.turnOn(notifications: BluetoothGattDescriptor): Boolean {
    val on = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        writeDescriptor(notifications, on) == BluetoothStatusCodes.SUCCESS
    } else {
        @Suppress("DEPRECATION")
        notifications.setValue(on) && writeDescriptor(notifications)
    }
}

/** Waits for the answer of the node: without it, a message could get lost and nobody would know. */
@SuppressLint("MissingPermission")
private fun BluetoothGatt.send(
    characteristic: BluetoothGattCharacteristic,
    message: ByteArray,
): Boolean {
    val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        writeCharacteristic(characteristic, message, type) == BluetoothStatusCodes.SUCCESS
    } else {
        characteristic.writeType = type
        @Suppress("DEPRECATION")
        characteristic.setValue(message) && writeCharacteristic(characteristic)
    }
}
