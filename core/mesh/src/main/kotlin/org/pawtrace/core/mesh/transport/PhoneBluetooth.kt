package org.pawtrace.core.mesh.transport

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.protocol.ProtocolProfile

/** Opens the [Gatt] of a node, or says what the user has to solve first. */
internal class PhoneBluetooth(
    private val context: Context,
    private val logger: Logger,
) {
    /** Null in a phone without Bluetooth, and then it is the same as turned off. */
    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun connect(
        address: String,
        profile: ProtocolProfile,
        events: GattEvents,
    ): Gatt {
        val phone = adapter
        val problem = problem() ?: LinkFailure.NOT_A_NODE.takeIf { !BluetoothAdapter.checkBluetoothAddress(address) }
        if (problem != null || phone == null) throw LinkException(problem ?: LinkFailure.BLUETOOTH_OFF)
        return PhoneGatt(context, phone.getRemoteDevice(address), profile, events, logger)
    }

    /** What the user has to solve, now and after each change. */
    fun blocker(): Flow<ConnectionFailure?> =
        callbackFlow {
            val watcher = BluetoothWatcher { trySend(problem()?.needsUser) }
            watcher.start(context)
            send(problem()?.needsUser)
            awaitClose { watcher.stop(context) }
        }.conflate().distinctUntilChanged()

    private fun problem(): LinkFailure? =
        when {
            !hasPermission() -> LinkFailure.PERMISSION_REVOKED
            adapter?.isEnabled != true -> LinkFailure.BLUETOOTH_OFF
            else -> null
        }

    private fun hasPermission() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
}
