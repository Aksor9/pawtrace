package org.pawtrace.core.mesh.transport

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_SCAN
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanRecord
import android.bluetooth.le.ScanResult
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.ParcelUuid
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val POCKET = "24:6F:28:AA:BB:CC"
private const val HOUSE = "24:6F:28:11:22:33"

/** The permissions changed in Android 12, so it runs before and after. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.R, Build.VERSION_CODES.BAKLAVA])
class PhoneScannerTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter
    private val radio get() = shadowOf(adapter.bluetoothLeScanner)
    private val profile = DefaultProtocolProfile.value
    private val seen = mutableListOf<AppResult<List<NearbyGateway>>>()

    @Before
    fun setUp() {
        shadowOf(adapter).setEnabled(true)
        shadowOf(app).grantPermissions(BLUETOOTH_SCAN, ACCESS_FINE_LOCATION)
        turnLocation(isOn = true)
    }

    private fun TestScope.search(): Job {
        val search = launch { PhoneScanner(app).search(profile, 15.seconds).collect(seen::add) }
        runCurrent()
        return search
    }

    private fun listener(): ScanCallback = radio.scanCallbacks.single()

    private fun turnLocation(isOn: Boolean) {
        val locations = shadowOf(app.getSystemService(LocationManager::class.java))
        locations.setProviderEnabled(LocationManager.GPS_PROVIDER, isOn)
        locations.setProviderEnabled(LocationManager.NETWORK_PROVIDER, isOn)
    }

    private fun hear(
        address: String,
        rssi: Int,
        name: String? = null,
    ) {
        // The length, the type 9 (its whole name) and the text.
        val said = name?.let { byteArrayOf((it.length + 1).toByte(), 9) + it.toByteArray() } ?: byteArrayOf()
        val record = ScanRecord::class.java.getMethod("parseFromBytes", ByteArray::class.java).invoke(null, said)
        val device = adapter.getRemoteDevice(address)
        val result = ScanResult(device, 0, 1, 0, 255, 127, rssi, 0, record as ScanRecord, 0)
        listener().onScanResult(1, result)
    }

    private fun node(
        address: String,
        name: String?,
        rssi: Int,
    ) = NearbyGateway(GatewayTarget.Ble(address), name, rssi)

    @Test
    fun `it lists the nodes in the order in which it hears them`() =
        runTest {
            val search = search()
            hear(POCKET, rssi = -60, name = "Pocket")
            hear(HOUSE, rssi = -90)
            hear(POCKET, rssi = -55)
            runCurrent()
            assertEquals(
                AppResult.Ok(listOf(node(POCKET, "Pocket", rssi = -55), node(HOUSE, name = null, rssi = -90))),
                seen.last(),
            )
            search.join()
            assertEquals(15_000, currentTime)
            assertTrue(radio.scanCallbacks.isEmpty())
        }

    @Test
    fun `it only listens to nodes, and until nobody looks`() =
        runTest {
            val search = search()
            val filters = radio.activeScans.single().scanFilters()
            assertEquals(listOf(ParcelUuid.fromString(profile.bleServiceUuid)), filters.map { it.serviceUuid })
            assertEquals(AppResult.Ok(emptyList()), seen.single())
            search.cancelAndJoin()
            assertTrue(radio.scanCallbacks.isEmpty())
        }

    @Test
    fun `it says why it can not listen`() =
        runTest {
            val isOld = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            shadowOf(app).denyPermissions(BLUETOOTH_SCAN, ACCESS_FINE_LOCATION)
            search().join()
            val notAllowed = if (isOld) AppError.LocationNotAllowed else AppError.BluetoothNotAllowed
            assertEquals(AppResult.Err(notAllowed), seen.single())

            shadowOf(app).grantPermissions(BLUETOOTH_SCAN, ACCESS_FINE_LOCATION)
            turnLocation(isOn = false)
            search().cancelAndJoin()
            assertEquals(if (isOld) AppResult.Err(AppError.LocationOff) else AppResult.Ok(emptyList()), seen.last())

            shadowOf(adapter).setEnabled(false)
            search().join()
            assertEquals(AppResult.Err(AppError.BluetoothOff), seen.last())
        }

    @Test
    fun `it ends if Android refuses, or if Bluetooth is turned off half way`() =
        runTest {
            val refused = search()
            listener().onScanFailed(2)
            refused.join()
            assertEquals(AppResult.Err(AppError.SearchFailed(2)), seen.last())

            val interrupted = search()
            shadowOf(adapter).setEnabled(false)
            app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
            shadowOf(Looper.getMainLooper()).idle()
            interrupted.join()
            assertEquals(AppResult.Err(AppError.BluetoothOff), seen.last())
        }
}
