package org.pawtrace.core.domain.mesh

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BluetoothAccessTest {
    private val profile = DefaultProtocolProfile.value
    private val own = NodePin("482913")

    private fun fixed(pin: String) = BluetoothAccess.fixed(isOn = true, NodePin(pin), profile)

    @Test
    fun `only the nodes that anyone can open get another PIN`() {
        val after = BluetoothAccess(isOn = true, BluetoothLock.OWN_PIN, own)
        assertEquals(after, fixed(profile.factoryPin).securedWith(own))
        assertEquals(after, BluetoothAccess(isOn = true, BluetoothLock.NONE).securedWith(own))
        assertEquals(fixed("604218"), fixed("604218").securedWith(own))
        val screen = BluetoothAccess(isOn = true, BluetoothLock.SCREEN_PIN)
        assertEquals(screen, screen.securedWith(own))
    }

    @Test
    fun `what the screens say of it`() {
        val states =
            listOf(
                fixed(profile.factoryPin),
                fixed("604218"),
                BluetoothAccess(isOn = true, BluetoothLock.NONE),
                BluetoothAccess(isOn = true, BluetoothLock.SCREEN_PIN),
                fixed(profile.factoryPin).copy(isOn = false),
            ).map { it.state }
        assertEquals(
            listOf(
                BluetoothState.FACTORY_PIN,
                BluetoothState.OWN_PIN,
                BluetoothState.NO_PIN,
                BluetoothState.SCREEN_PIN,
                BluetoothState.OFF,
            ),
            states,
        )
        assertEquals(listOf(true, false, true, false, false), states.map { it.isOpen })
    }

    @Test
    fun `a PIN only has digits`() {
        assertFailsWith<IllegalArgumentException> { NodePin("") }
        assertFailsWith<IllegalArgumentException> { NodePin("12a456") }
    }
}
