package org.pawtrace.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class MegabytesTest {
    @Test
    fun `more than two gigabytes fit`() {
        assertEquals(1_048_576, 1.megabytes)
        assertEquals(274_877_906_944, 262_144.megabytes)
    }
}
