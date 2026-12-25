package org.pawtrace.core.designsystem.chart

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ValueScaleTest {
    @Test
    fun `it has round numbers around the values`() {
        val altitudes = ValueScale.of(listOf(1_487.0, 1_720.0, 1_633.0), minSpan = 50.0, fromZero = false)
        assertEquals(ValueScale(1_400.0, 1_800.0, step = 100.0), altitudes)
        val speeds = ValueScale.of(listOf(0.4, 5.6), minSpan = 5.0, fromZero = true)
        assertEquals(ValueScale(0.0, 6.0, step = 2.0), speeds)
    }

    @Test
    fun `what is flat looks flat`() {
        val scale = ValueScale.of(listOf(1_500.0, 1_502.0), minSpan = 50.0, fromZero = false)
        assertEquals(ValueScale(1_460.0, 1_540.0, step = 20.0), scale)
        assertEquals(ValueScale(0.0, 6.0, step = 2.0), ValueScale.of(emptyList(), minSpan = 5.0, fromZero = true))
        assertEquals(ValueScale(0.0, 6.0, step = 2.0), ValueScale.of(listOf(0.0), minSpan = 5.0, fromZero = true))
    }

    @Test
    fun `only the numbers that need decimals have them`() {
        assertEquals(0, ValueScale(0.0, 60.0, step = 20.0).decimals)
        assertEquals(0, ValueScale(0.0, 3.0, step = 1.0).decimals)
        assertEquals(1, ValueScale(0.0, 1.5, step = 0.5).decimals)
        assertEquals(2, ValueScale(0.0, 0.1, step = 0.05).decimals)
    }

    @Test
    fun `all the values are always in it, with few lines`() {
        repeat(500) { seed ->
            val random = Random(seed)
            val base = random.nextDouble(-100.0, 4_000.0)
            val values = List(random.nextInt(1, 20)) { base + random.nextDouble(0.0, 1_500.0) }
            val scale = ValueScale.of(values, minSpan = 10.0, fromZero = false)
            assertTrue(values.all { it in scale.low..scale.high }, "Seed $seed: $scale")
            assertTrue((scale.high - scale.low) / scale.step in 0.99..5.01, "Seed $seed: $scale")
        }
    }
}
