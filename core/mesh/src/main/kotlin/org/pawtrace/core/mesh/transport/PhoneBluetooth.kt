package org.pawtrace.core.mesh.transport

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.protocol.ProtocolProfile

/** Opens the [Gatt] of a node, or says what the user has to solve first. */
internal class PhoneBluetooth(
    private val context: Context,
    private val logger: Logger,
) {
    fun connect(
        address: String,
        profile: ProtocolProfile,
        events: GattEvents,
    ): Gatt {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val problem =
            when {
                !hasPermission() -> LinkFailure.PERMISSION_REVOKED
                adapter?.isEnabled != true -> LinkFailure.BLUETOOTH_OFF
                !BluetoothAdapter.checkBluetoothAddress(address) -> LinkFailure.NOT_A_NODE
                else -> null
            }
        // A phone without Bluetooth has no adapter, and then it is the same as turned off.
        if (problem != null || adapter == null) throw LinkException(problem ?: LinkFailure.BLUETOOTH_OFF)
        return PhoneGatt(context, adapter.getRemoteDevice(address), profile, events, logger)
    }

    private fun hasPermission() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
}
