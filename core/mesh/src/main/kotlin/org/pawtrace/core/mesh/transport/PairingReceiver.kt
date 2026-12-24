package org.pawtrace.core.mesh.transport

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build

/** Tells [events] when Android asks for the PIN of [device], and when it stops asking. */
internal class PairingReceiver(
    private val device: BluetoothDevice,
    private val events: GattEvents,
) : BroadcastReceiver() {
    fun register(context: Context) {
        context.registerReceiver(this, IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED))
    }

    fun unregister(context: Context) = context.unregisterReceiver(this)

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.device() == device) {
            val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
            events.onPairing(isPairing = state == BluetoothDevice.BOND_BONDING)
        }
    }

    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
}
