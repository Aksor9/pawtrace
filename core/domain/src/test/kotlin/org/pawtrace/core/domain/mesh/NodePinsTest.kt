package org.pawtrace.core.domain.mesh

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NodePinsTest {
    private val factory = DefaultProtocolProfile.value.factoryPin
    private val masker = SecretMasker()
    private val secrets = InMemorySecretStore()
    private val pins = nodePins(secrets, masker)
    private val node = NodeNum(7)
    private val pin = NodePin("482913")
    private val bluetooth = GatewayTarget.Ble("24:6F:28:aa:bb:cc")

    @Test
    fun `each node gets another PIN of six digits, which is never that of the factory`() =
        runTest {
            val all = List(200) { assertNotNull(pins.proposalFor(NodeNum(it.toLong() + 1)).getOrNull()).reveal() }
            assertTrue(all.all { it.length == factory.length && it != factory && !it.startsWith("0") }, "$all")
            assertTrue(all.toSet().size > 190, "$all")
            assertEquals(AppResult.Ok(null), pins.read(NodeNum(1)), "To propose it does not change what is known")
        }

    @Test
    fun `a node that has one keeps it`() =
        runTest {
            pins.save(node, pin)
            assertEquals(AppResult.Ok(pin), pins.proposalFor(node))
            assertNotEquals(AppResult.Ok(pin), pins.proposalFor(NodeNum(8)))
        }

    @Test
    fun `the phone finds it by the Bluetooth address, also after a change by radio`() =
        runTest {
            assertNull(pins.at(bluetooth.address))
            pins.save(node, pin, bluetooth)
            assertEquals(pin, pins.at("24:6F:28:AA:BB:CC"))
            val other = NodePin("604218")
            pins.save(node, other, GatewayTarget.Tcp("192.168.1.20", 4403))
            assertEquals(other, pins.at(bluetooth.address))
            assertEquals(AppResult.Ok(KnownPin(other, bluetooth.address)), pins.read(node))
        }

    @Test
    fun `it is never in a text`() =
        runTest {
            val proposed = assertNotNull(pins.proposalFor(node).getOrNull())
            pins.save(NodeNum(8), pin)
            for (one in listOf(proposed, pin)) {
                assertFalse(
                    one.reveal() in "$one ${KnownPin(one)} ${BluetoothAccess(true, BluetoothLock.OWN_PIN, one)}",
                )
                assertFalse(one.reveal() in masker.mask("It pairs with ${one.reveal()} now"))
            }
            // Another process of the app reads it, and logs it by mistake.
            val later = SecretMasker()
            nodePins(secrets, later).read(NodeNum(8))
            assertFalse(pin.reveal() in later.mask("PIN ${pin.reveal()}"))
        }
}
