package org.pawtrace.core.geo

import org.pawtrace.core.model.LatLonE7
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PrivacyTruncationTest {
    private val pyrenees = LatLonE7.ofDegrees(42.6315, 0.6577)

    @Test
    fun `all the bits add no error`() {
        assertEquals(0.0, PrivacyTruncation.radiusM(pyrenees, 32))
    }

    /** Meshtastic documents the half cell of 13 bits as about 2.9 km, and each bit halves it. */
    @Test
    fun `the radius is the diagonal of half a cell`() {
        val equator = LatLonE7(0, 0)
        assertEquals(2_918.0 * sqrt(2.0), PrivacyTruncation.radiusM(equator, 13), absoluteTolerance = 5.0)
        val ratio = PrivacyTruncation.radiusM(equator, 13) / PrivacyTruncation.radiusM(equator, 14)
        assertEquals(2.0, ratio, absoluteTolerance = 1e-6)
    }

    /** 13 bits are half cells of 0.0262144 degrees, and the side closest to the equator is at 42.6052856. */
    @Test
    fun `the cell is narrower far from the equator`() {
        assertEquals(3_623.4, PrivacyTruncation.radiusM(pyrenees, 13), absoluteTolerance = 0.1)
    }

    @Test
    fun `the real position is always inside the radius`() {
        val random = Random(seed = 7)
        repeat(2_000) {
            val real =
                LatLonE7(random.nextInt(-850_000_000, 850_000_000), random.nextInt(-1_790_000_000, 1_790_000_000))
            val bits = random.nextInt(10, 32)
            val sent = LatLonE7(truncate(real.latE7, bits), truncate(real.lonE7, bits))
            val error = Geodesy.distanceM(real, sent)
            // The ellipsoid is up to 0.4 % away from the sphere of the estimate.
            assertTrue(error <= PrivacyTruncation.radiusM(sent, bits) * 1.004, "$real with $bits bits: $error m")
        }
    }

    @Test
    fun `an impossible number of bits is rejected`() {
        assertFailsWith<IllegalArgumentException> { PrivacyTruncation.radiusM(pyrenees, 0) }
        assertFailsWith<IllegalArgumentException> { PrivacyTruncation.radiusM(pyrenees, 33) }
    }

    /** What the firmware does in `PositionModule`. */
    private fun truncate(
        value: Int,
        bits: Int,
    ): Int = (value and (-1 shl (32 - bits))) + (1 shl (31 - bits))
}
