package org.pawtrace.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class PercentTest {
    @Test
    fun `a percentage is a part of a value`() {
        assertEquals(30.0, 10.percentOf(300.0))
        assertEquals(0.0, 0.percentOf(300.0))
        assertEquals(300.0, 100.percentOf(300.0))
    }
}
