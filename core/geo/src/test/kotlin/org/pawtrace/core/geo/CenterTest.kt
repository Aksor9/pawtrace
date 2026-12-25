package org.pawtrace.core.geo

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.pawtrace.core.model.LatLonE7
import kotlin.test.assertEquals

class CenterTest {
    private fun of(vararg positions: Pair<Double, Double>) =
        medianOf(positions.map { (latitude, longitude) -> LatLonE7.ofDegrees(latitude, longitude) })

    @Test
    fun `a wrong position does not move the middle`() {
        val center = of(42.0 to 1.0, 42.0002 to 1.0002, 42.0001 to 1.0001, 48.0 to 7.0)
        assertEquals(LatLonE7.ofDegrees(42.00015, 1.00015), center)
    }

    @Test
    fun `it works on both sides of the antimeridian`() {
        assertEquals(179.9999, of(-17.0 to 179.9998, -17.0 to -179.9999, -17.0 to 179.9999).longitude)
        assertEquals(-179.9999, of(-17.0 to -179.9998, -17.0 to 179.9999, -17.0 to -179.9999).longitude)
    }

    @Test
    fun `one position is its own middle, and none has none`() {
        assertEquals(LatLonE7.ofDegrees(42.0, 1.0), of(42.0 to 1.0))
        assertThrows<IllegalArgumentException> { of() }
    }
}
