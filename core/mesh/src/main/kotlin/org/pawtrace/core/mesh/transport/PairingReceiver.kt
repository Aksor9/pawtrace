package org.pawtrace.core.mesh.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import org.pawtrace.core.domain.mesh.NodePin

/**
 * Tells [events] when Android asks for the PIN of [device], and when it stops asking. If the app knows the [pin], it
 * answers instead of the user.
 */
internal class PairingReceiver(
    private val device: BluetoothDevice,
    private val events: GattEvents,
    private val pin: NodePin?,
) : BroadcastReceiver() {
    fun register(context: Context) {
        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        if (pin != null) {
            filter.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
            // Before the system, which shows the request to the user.
            filter.priority = IntentFilter.SYSTEM_HIGH_PRIORITY
        }
        context.registerReceiver(this, filter)
    }

    fun unregister(context: Context) = context.unregisterReceiver(this)

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.device() != device) return
        if (intent.action == BluetoothDevice.ACTION_PAIRING_REQUEST) {
            // If Android does not take it, the user writes it as always.
            if (intent.asksForPin && answer() && isOrderedBroadcast) abortBroadcast()
        } else {
            val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
            events.onPairing(isPairing = state == BluetoothDevice.BOND_BONDING)
        }
    }

    private val Intent.asksForPin: Boolean
        get() =
            getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, BluetoothDevice.ERROR) ==
                BluetoothDevice.PAIRING_VARIANT_PIN

    // Deprecated in Android 17 with nothing in its place. Where it does nothing, the user writes the PIN.
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun answer(): Boolean =
        try {
            pin != null && device.setPin(pin.reveal().encodeToByteArray())
        } catch (_: SecurityException) {
            // The user has just taken the permission away.
            false
        }

    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
}
