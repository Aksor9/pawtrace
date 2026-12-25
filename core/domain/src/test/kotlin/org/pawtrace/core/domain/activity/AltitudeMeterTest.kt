package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AltitudeMeterTest {
    private fun climbOf(
        vararg altitudesM: Double,
        window: Int = 1,
        hysteresisM: Int = 5,
    ) = AltitudeMeter(window, hysteresisM).apply { altitudesM.forEach(::add) }.climb

    @Test
    fun `it goes from one end to the other of each slope`() {
        assertEquals(Climb(30.0, 20.0, 100.0, 120.0), climbOf(100.0, 103.0, 120.0, 118.0, 100.0, 110.0))
        assertEquals(Climb(0.0, 50.0, 50.0, 100.0), climbOf(100.0, 98.0, 50.0))
    }

    @Test
    fun `small changes do not count`() {
        assertEquals(Climb(0.0, 0.0, 98.0, 102.0), climbOf(100.0, 102.0, 98.0, 101.0, 99.0))
        assertEquals(Climb(20.0, 0.0, 100.0, 120.0), climbOf(100.0, 110.0, 106.0, 120.0, 117.0))
        assertEquals(Climb(24.0, 7.0, 100.0, 120.0), climbOf(100.0, 110.0, 106.0, 120.0, 117.0, hysteresisM = 0))
        assertEquals(Climb(0.0, 0.0, 7.0, 7.0), climbOf(7.0, 7.0, hysteresisM = 0))
    }

    @Test
    fun `one wrong altitude is not a peak, and the ends stay`() {
        val smooth = climbOf(100.0, 110.0, 900.0, 130.0, 140.0, window = 3)
        assertEquals(Climb(40.0, 0.0, 100.0, 140.0), smooth)
        assertEquals(smooth, climbOf(100.0, 110.0, 900.0, 130.0, 140.0, window = 5))
    }

    @Test
    fun `a gap is not a slope`() {
        val meter = AltitudeMeter(window = 3, hysteresisM = 5)
        assertNull(meter.climb)
        listOf(100.0, 120.0).forEach(meter::add)
        meter.cut()
        meter.cut()
        listOf(500.0, 480.0).forEach(meter::add)
        assertEquals(Climb(20.0, 20.0, 100.0, 500.0), meter.climb)
        assertEquals(Climb(20.0, 20.0, 100.0, 500.0), meter.climb, "To look at it changes nothing")
    }
}
