package org.pawtrace.core.model

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What goes to files and codes has to come back as it was. */
class TextFormsTest {
    @Test
    fun `a colour as text`() {
        listOf(0xFF00_0000, 0xFF00_00FF, 0xFFE0_7A5F, 0xFFFF_FFFF).map(::ColorArgb).forEach {
            assertEquals(it, ColorArgb.ofHex(it.hex))
        }
        assertEquals("#0000FF", ColorArgb(0xFF00_00FF).hex)
        assertEquals(ColorArgb(0xFFE0_7A5F), ColorArgb.ofHex("#e07a5f"))
        listOf("", "#", "E07A5F", "#E07A5", "#E07A5F0", "#E07A5G", "#-07A5F").forEach {
            assertNull(ColorArgb.ofHex(it), it)
        }
    }

    @Test
    fun `the number of a node as text`() {
        listOf(1L, 0xA1B2_C3D4, 0xFFFF_FFFE).map(::NodeNum).forEach { assertEquals(it, NodeNum.ofUserId(it.userId)) }
        assertEquals("!0000000a", NodeNum(10).userId)
        listOf("", "!", "a1b2c3d4", "!0", "!xyz", "!ffffffff", "!-1", "!1a1b2c3d4").forEach {
            assertNull(NodeNum.ofUserId(it), it)
        }
    }
}
