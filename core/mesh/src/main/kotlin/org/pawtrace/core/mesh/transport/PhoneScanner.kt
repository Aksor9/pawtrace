package org.pawtrace.core.mesh.transport

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_SCAN
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.protocol.ProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import kotlin.time.Duration

/** Listens to the nodes that announce themselves by Bluetooth (RF-CON-01). */
internal class PhoneScanner(
    private val context: Context,
) {
    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    /** It ends after [limit], or with an error if the phone can not listen, now or half way. */
    fun search(
        profile: ProtocolProfile,
        limit: Duration,
    ): Flow<AppResult<List<NearbyGateway>>> =
        callbackFlow {
            val listener = Listener(this)
            val watcher = BluetoothWatcher { problem()?.let { fail(it) } }
            watcher.start(context)
            val problem = problem()
            if (problem == null) {
                trySend(AppResult.Ok(emptyList()))
                start(profile, listener)
                launch {
                    delay(limit)
                    channel.close()
                }
            } else {
                fail(problem)
            }
            awaitClose {
                watcher.stop(context)
                stop(listener)
            }
        }.conflate()

    // [problem] has just checked the permission.
    @SuppressLint("MissingPermission")
    private fun start(
        profile: ProtocolProfile,
        listener: ScanCallback,
    ) {
        val nodes = ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(profile.bleServiceUuid)).build()
        // The user is looking at the list, and it lasts some seconds.
        val fast = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        adapter?.bluetoothLeScanner?.startScan(listOf(nodes), fast, listener)
    }

    /** When Bluetooth is off, Android has already stopped the search. */
    @SuppressLint("MissingPermission")
    private fun stop(listener: ScanCallback) {
        if (problem() == null) adapter?.bluetoothLeScanner?.stopScan(listener)
    }

    /** Before Android 12, listening by Bluetooth counted as knowing where the user is. */
    private fun problem(): AppError? {
        val isOld = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        return when {
            isOld && !isGranted(ACCESS_FINE_LOCATION) -> AppError.LocationNotAllowed
            !isOld && !isGranted(BLUETOOTH_SCAN) -> AppError.BluetoothNotAllowed
            adapter?.isEnabled != true -> AppError.BluetoothOff
            isOld && !isLocationOn() -> AppError.LocationOff
            else -> null
        }
    }

    private fun isGranted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun isLocationOn() =
        context
            .getSystemService(LocationManager::class.java)
            .getProviders(true)
            .any { it != LocationManager.PASSIVE_PROVIDER }
}

/** They keep the order in which they were heard, so that the list does not move under the finger. */
private class Listener(
    private val found: SendChannel<AppResult<List<NearbyGateway>>>,
) : ScanCallback() {
    private val nodes = linkedMapOf<String, NearbyGateway>()

    override fun onScanResult(
        callbackType: Int,
        result: ScanResult,
    ) {
        val address = result.device.address
        // The name comes only in some of the announcements.
        val name = result.scanRecord?.deviceName?.ifBlank { null } ?: nodes[address]?.name
        nodes[address] = NearbyGateway(GatewayTarget.Ble(address), name, result.rssi)
        found.trySend(AppResult.Ok(nodes.values.toList()))
    }

    override fun onScanFailed(errorCode: Int) = found.fail(AppError.SearchFailed(errorCode))
}

private fun SendChannel<AppResult<List<NearbyGateway>>>.fail(error: AppError) {
    trySend(AppResult.Err(error))
    close()
}
