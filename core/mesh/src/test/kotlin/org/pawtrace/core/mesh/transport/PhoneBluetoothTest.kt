package org.pawtrace.core.mesh.transport

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.app.Activity
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile.STATE_DISCONNECTED
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.ByteString
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.TransportState
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.nodePins
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ADDRESS = "24:6F:28:AA:BB:CC"

private const val AUTHENTICATION_FAILURE = BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION

/** The calls of `BluetoothGatt` changed in Android 13, so it runs before and after. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.R, Build.VERSION_CODES.BAKLAVA])
class PhoneBluetoothTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter
    private val device: BluetoothDevice = adapter.getRemoteDevice(ADDRESS)
    private val profile = DefaultProtocolProfile.value
    private val logs = mutableListOf<String>()
    private val logger =
        object : Logger {
            override fun log(
                level: LogLevel,
                tag: String,
                message: String,
                throwable: Throwable?,
            ) {
                logs += message
            }
        }
    private val pins = nodePins()
    private val transports = Transports(app, logger, Dispatchers.IO, pins)

    private val toRadio = characteristic(profile.bleToRadioUuid, BluetoothGattCharacteristic.PROPERTY_WRITE)
    private val fromRadio = characteristic(profile.bleFromRadioUuid, BluetoothGattCharacteristic.PROPERTY_READ)
    private val fromNum = characteristic(profile.bleFromNumUuid, BluetoothGattCharacteristic.PROPERTY_NOTIFY)
    private val service =
        BluetoothGattService(UUID.fromString(profile.bleServiceUuid), BluetoothGattService.SERVICE_TYPE_PRIMARY)

    private fun characteristic(
        uuid: String,
        property: Int,
    ) = BluetoothGattCharacteristic(UUID.fromString(uuid), property, 0)

    @Before
    fun aPhoneWithBluetooth() {
        shadowOf(app).grantPermissions(BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
        val switch = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        fromNum.addDescriptor(BluetoothGattDescriptor(switch, BluetoothGattDescriptor.PERMISSION_WRITE))
        listOf(toRadio, fromRadio, fromNum).forEach(service::addCharacteristic)
        answer(ByteArray(0))
    }

    @Suppress("DEPRECATION")
    private fun answer(message: ByteArray) {
        fromRadio.value = message
    }

    private val transport = assertNotNull(transports.transport(GatewayTarget.Ble(ADDRESS), profile))

    private fun gatt(): BluetoothGatt = shadowOf(device).bluetoothGatts.last()

    private fun TestScope.connecting() = async { runCatching { transport.connect() } }.also { runCurrent() }

    /** The node answers, and offers [offered]. */
    private fun nodeAppears(offered: BluetoothGattService = service) {
        shadowOf(gatt()).addDiscoverableService(offered)
        shadowOf(gatt()).allowCharacteristicNotification(fromNum)
        shadowOf(gatt()).notifyConnection(ADDRESS)
    }

    private fun announcePairing(state: Int) {
        shadowOf(device).setBondState(state)
        val intent =
            Intent(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                .putExtra(BluetoothDevice.EXTRA_BOND_STATE, state)
        app.sendBroadcast(intent)
        shadowOf(app.mainLooper).idle()
    }

    private suspend fun failure() = assertFailsWith<LinkException> { transport.connect() }.failure

    @Test
    fun `it connects with the characteristics of the profile`() =
        runTest {
            val connecting = connecting()
            assertEquals(TransportState.Connecting, transport.state.value)
            nodeAppears()
            connecting.await().getOrThrow()
            assertEquals(TransportState.Connected, transport.state.value)
            assertTrue(logs.any { "MTU 512" in it })
            assertFalse(logs.any { ADDRESS in it })
        }

    @Test
    fun `messages go to and from the node`() =
        runTest {
            val connecting = connecting()
            nodeAppears()
            connecting.await().getOrThrow()

            answer(byteArrayOf(1, 2, 3))
            val received =
                async { runCatching { transport.frames().collect { throw Received(it.bytes.toByteArray()) } } }
            runCurrent()
            val callback = shadowOf(gatt()).gattCallback
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                callback.onCharacteristicChanged(gatt(), fromNum, byteArrayOf(1))
            } else {
                callback.onCharacteristicChanged(gatt(), fromNum)
            }
            val frame = assertIs<Received>(received.await().exceptionOrNull()).bytes
            assertContentEquals(byteArrayOf(0x94.toByte(), 0xC3.toByte(), 0, 3, 1, 2, 3), frame)

            transport.send(Frame(ByteString.of(0x94.toByte(), 0xC3.toByte(), 0, 1, 9)))
            assertContentEquals(byteArrayOf(9), shadowOf(gatt()).latestWrittenBytes)
        }

    private class Received(
        val bytes: ByteArray,
    ) : Exception()

    @Test
    fun `disconnecting closes the connection of Android`() =
        runTest {
            val connecting = connecting()
            nodeAppears()
            connecting.await().getOrThrow()
            transport.disconnect()
            assertTrue(shadowOf(gatt()).isClosed)
            assertEquals(TransportState.Disconnected, transport.state.value)
        }

    @Test
    fun `it knows when Android asks for the PIN`() =
        runTest {
            val connecting = connecting()
            announcePairing(BluetoothDevice.BOND_BONDING)
            runCurrent()
            assertEquals(TransportState.Bonding, transport.state.value)
            announcePairing(BluetoothDevice.BOND_BONDED)
            runCurrent()
            assertEquals(TransportState.Connecting, transport.state.value)
            nodeAppears()
            assertTrue(connecting.await().isSuccess)
        }

    @Test
    fun `another device is not a node`() =
        runTest {
            val connecting = connecting()
            nodeAppears(BluetoothGattService(UUID.randomUUID(), BluetoothGattService.SERVICE_TYPE_PRIMARY))
            val error = assertIs<LinkException>(connecting.await().exceptionOrNull())
            assertEquals(LinkFailure.NOT_A_NODE, error.failure)
            assertTrue(shadowOf(gatt()).isClosed)
        }

    @Test
    fun `it says that Bluetooth is off`() =
        runTest {
            shadowOf(adapter).setEnabled(false)
            assertEquals(LinkFailure.BLUETOOTH_OFF, failure())
        }

    @Test
    @Config(sdk = [Build.VERSION_CODES.BAKLAVA])
    fun `it says that the permission is missing`() =
        runTest {
            shadowOf(app).denyPermissions(BLUETOOTH_CONNECT)
            assertEquals(LinkFailure.PERMISSION_REVOKED, failure())
        }

    @Test
    fun `an address that is not of Bluetooth is not a node`() =
        runTest {
            val wrong = assertNotNull(transports.transport(GatewayTarget.Ble("not an address"), profile))
            assertEquals(LinkFailure.NOT_A_NODE, assertFailsWith<LinkException> { wrong.connect() }.failure)
        }

    @Test
    fun `each kind of gateway has its transport`() {
        assertTrue(transport.linkDropsOnRestartCommands)
        val tcp = assertNotNull(transports.transport(GatewayTarget.Tcp("10.0.0.7", 4403), profile))
        assertFalse(tcp.linkDropsOnRestartCommands)
        assertFalse(transport.identity == tcp.identity)
        assertNull(transports.transport(GatewayTarget.Usb("1", 115_200), profile))
        assertNull(transports.transport(GatewayTarget.Simulated("demo"), profile))
    }

    @Test
    fun `it says what stops it, also after the user changes it`() =
        runTest {
            shadowOf(app).denyPermissions(BLUETOOTH_CONNECT)
            val seen = mutableListOf<ConnectionFailure?>()
            val target = GatewayTarget.Ble(ADDRESS)
            val watching =
                backgroundScope.launch(
                    Dispatchers.Unconfined,
                ) { transports.blocker(target).collect(seen::add) }

            // The user allows it in the screen of Android, and comes back.
            shadowOf(app).grantPermissions(BLUETOOTH_CONNECT)
            val screen = Robolectric.buildActivity(Activity::class.java).setup()
            assertNull(seen.last())
            turnBluetooth(isOn = false)
            assertEquals(ConnectionFailure.BLUETOOTH_OFF, seen.last())
            turnBluetooth(isOn = true)
            assertNull(seen.last())

            watching.cancelAndJoin()
            val before = seen.size
            turnBluetooth(isOn = false)
            screen.pause().stop().destroy()
            assertEquals(before, seen.size)
        }

    @Test
    fun `a gateway of the local network does not need Bluetooth`() =
        runTest {
            shadowOf(adapter).setEnabled(false)
            assertNull(transports.blocker(GatewayTarget.Tcp("192.168.1.20", 4403)).first())
        }

    private fun turnBluetooth(isOn: Boolean) {
        shadowOf(adapter).setEnabled(isOn)
        app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** @return whether the system still asks the user. */
    private fun androidAsks(variant: Int = BluetoothDevice.PAIRING_VARIANT_PIN): Boolean {
        val request =
            Intent(BluetoothDevice.ACTION_PAIRING_REQUEST)
                .putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                .putExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, variant)
        var isAsking = false
        val system =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    isAsking = true
                }
            }
        app.registerReceiver(system, IntentFilter(BluetoothDevice.ACTION_PAIRING_REQUEST), Context.RECEIVER_EXPORTED)
        app.sendOrderedBroadcast(request, null)
        shadowOf(app.mainLooper).idle()
        app.unregisterReceiver(system)
        return isAsking
    }

    private suspend fun knowsPin() = pins.save(NodeNum(7), NodePin("482913"), GatewayTarget.Ble(ADDRESS))

    @Test
    fun `the app gives the PIN that it knows, so the user does not have to`() =
        runTest {
            knowsPin()
            val connecting = connecting()
            assertTrue(androidAsks(variant = BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION))
            assertNull(shadowOf(device).pin)
            assertFalse(androidAsks())
            assertContentEquals("482913".encodeToByteArray(), shadowOf(device).pin)
            nodeAppears()
            connecting.await().getOrThrow()
            assertFalse(logs.any { "482913" in it })
        }

    @Test
    fun `without a PIN, the user writes it`() =
        runTest {
            val connecting = connecting()
            assertTrue(androidAsks())
            assertNull(shadowOf(device).pin)
            connecting.cancel()
        }

    @Test
    fun `a PIN that is not right any more is not given twice`() =
        runTest {
            knowsPin()
            val connecting = connecting()
            assertFalse(androidAsks())
            announcePairing(BluetoothDevice.BOND_BONDING)
            announcePairing(BluetoothDevice.BOND_NONE)
            shadowOf(gatt()).gattCallback.onConnectionStateChange(gatt(), AUTHENTICATION_FAILURE, STATE_DISCONNECTED)
            assertEquals(
                LinkFailure.PAIRING_REJECTED,
                assertIs<LinkException>(connecting.await().exceptionOrNull()).failure,
            )
            val again = connecting()
            assertTrue(androidAsks())
            again.cancel()
        }
}
