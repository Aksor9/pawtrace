package org.pawtrace.core.domain.command

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.BluetoothAccess
import org.pawtrace.core.domain.mesh.BluetoothLock
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.KnownPin
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

/** What reaches a collar when its owner changes who can change it. */
@OptIn(ExperimentalCoroutinesApi::class)
class CollarOrdersTest {
    private val mesh = FakeMeshGateway()
    private val pins = nodePins()
    private val collar = Samples.NODE
    private val marta = PublicKey("bWFydGE=")
    private val luis = PublicKey("bHVpcw==")

    /** The only order that leaves for that command. */
    private suspend fun TestScope.orderOf(
        type: CommandType,
        key: PublicKey? = null,
    ): CollarOrder {
        mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
        assertIs<AppResult.Ok<*>>(start().submit(collar, type, key = key))
        runCurrent()
        val (node, order) = mesh.orders.single()
        assertEquals(collar, node)
        return order
    }

    private fun TestScope.start(): CommandScheduler {
        val scheduler =
            CommandScheduler(
                mesh,
                InMemoryCommandRepository(),
                InMemoryIntervalRepository(),
                InMemorySettingsRepository(),
                { Samples.START + testScheduler.currentTime.milliseconds },
                MaskingLogger(SecretMasker()) {},
                DefaultProtocolProfile.value,
                pins,
            )
        backgroundScope.launch { scheduler.run() }
        runCurrent()
        return scheduler
    }

    private suspend fun savedPin(): NodePin? = assertIs<AppResult.Ok<KnownPin?>>(pins.read(collar)).value?.pin

    @Test
    fun `it asks who can change it, and who can connect`() {
        runTest { assertEquals(CollarOrder.ReadAdministrators, orderOf(CommandType.READ_ADMINISTRATORS)) }
        mesh.orders.clear()
        runTest { assertEquals(CollarOrder.ReadBluetooth, orderOf(CommandType.READ_BLUETOOTH)) }
    }

    @Test
    fun `it adds an administrator to those of the collar`() =
        runTest {
            val order = assertIs<CollarOrder.ChangeAdministrators>(orderOf(CommandType.ADD_ADMINISTRATOR, luis))
            assertEquals(AppResult.Ok(setOf(marta, luis)), order.change(setOf(marta)))
        }

    @Test
    fun `it removes an administrator from those of the collar`() =
        runTest {
            val order = assertIs<CollarOrder.ChangeAdministrators>(orderOf(CommandType.REMOVE_ADMINISTRATOR, luis))
            assertEquals(AppResult.Ok(setOf(marta)), order.change(setOf(marta, luis)))
        }

    @Test
    fun `without Bluetooth, it keeps its PIN for when it has it again`() =
        runTest {
            val pin = NodePin("482913")
            val order = assertIs<CollarOrder.ChangeBluetooth>(orderOf(CommandType.TURN_OFF_BLUETOOTH))
            val now = BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, pin)
            assertEquals(now.copy(isOn = false), order.change(now))
        }

    @Test
    fun `the Bluetooth comes back with the PIN that the phone keeps`() =
        runTest {
            val pin = NodePin("482913")
            pins.save(collar, pin)
            val order = assertIs<CollarOrder.ChangeBluetooth>(orderOf(CommandType.TURN_ON_BLUETOOTH))
            val factory = BluetoothAccess(isOn = false, BluetoothLock.FACTORY_PIN)
            assertEquals(BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, pin), order.change(factory))
        }

    @Test
    fun `the phone keeps the PIN that a collar says, but not that of the factory`() =
        runTest {
            start()
            val factory = NodePin(DefaultProtocolProfile.value.factoryPin)
            mesh.events.emit(report(BluetoothLock.FACTORY_PIN, factory))
            runCurrent()
            assertNull(savedPin())

            val own = NodePin("482913")
            mesh.events.emit(report(BluetoothLock.OWN_PIN, own))
            runCurrent()
            assertEquals(own, savedPin())
        }

    private fun report(
        lock: BluetoothLock,
        pin: NodePin,
    ) = MeshEvent.BluetoothReported(collar, BluetoothAccess(isOn = true, lock, pin))
}
