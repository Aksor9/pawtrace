package org.pawtrace.core.mapui.grid

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RoundNumbersTest {
    @Test
    fun `it finds the nearest one below`() =
        assertEquals(
            listOf(0.2, 0.5, 1.0, 1.0, 2.0, 5.0, 10.0, 500.0),
            listOf(0.2, 0.99, 1.0, 1.9, 4.9, 9.9, 10.0, 999.0).map(RoundNumbers::atMost),
        )

    @Test
    fun `it finds the nearest one above`() =
        assertEquals(
            listOf(0.2, 1.0, 1.0, 2.0, 5.0, 10.0, 10.0, 1000.0),
            listOf(0.2, 0.99, 1.0, 1.9, 4.9, 9.9, 10.0, 999.0).map(RoundNumbers::atLeast),
        )

    @Test
    fun `there is none for zero`() {
        assertFailsWith<IllegalArgumentException> { RoundNumbers.atMost(0.0) }
    }
}
