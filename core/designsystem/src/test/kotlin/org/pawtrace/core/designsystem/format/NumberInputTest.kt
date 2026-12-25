package org.pawtrace.core.designsystem.format

import org.junit.Test
import org.pawtrace.core.domain.settings.Units
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NumberInputTest {
    @Test
    fun `what is stored is always metric`() {
        val feet = NumberInput(Measure.DISTANCE, 20..20_000, Units.IMPERIAL)
        assertEquals(66..65_616, feet.range)
        assertEquals("984", feet.write(300))
        assertEquals(300, feet.read("984"))
        assertEquals(16, NumberInput(Measure.SPEED, 3..100, Units.IMPERIAL).read("10"))
        assertEquals(300, NumberInput(Measure.DISTANCE, 20..20_000, Units.METRIC).read(" 300 "))
        assertEquals(120, NumberInput(Measure.SECONDS, 10..3_600, Units.IMPERIAL).read("120"))
    }

    @Test
    fun `it accepts all that it says, and nothing else`() {
        val feet = NumberInput(Measure.DISTANCE, 20..20_000, Units.IMPERIAL)
        assertEquals(20, feet.read("${feet.range.first}"))
        assertEquals(20_000, feet.read("${feet.range.last}"))
        listOf("65", "65617", "", "-70", "3 00", "a").forEach { assertNull(feet.read(it)) }
    }
}
