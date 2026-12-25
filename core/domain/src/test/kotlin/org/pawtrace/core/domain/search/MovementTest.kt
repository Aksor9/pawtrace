package org.pawtrace.core.domain.search

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class MovementTest {
    private val thresholds = FreshnessThresholds(live = 2.minutes, stale = 5.minutes, lost = 15.minutes)

    /** One a minute, after walking so many metres to the north-east. */
    private fun walk(vararg meters: Int): List<PositionFix> =
        meters.mapIndexed { minute, distanceM ->
            Samples.fix(minute).copy(position = Geodesy.destination(Samples.PLACE, NORTH_EAST, distanceM.toDouble()))
        }

    private fun of(
        fixes: List<PositionFix>,
        maxSpeedKmh: Int = 50,
    ) = movementOf(fixes, thresholds, maxSpeedKmh, AppSettings.DEFAULT)

    @Test
    fun `an animal that walks has a direction and a speed`() {
        for (fixes in listOf(walk(0, 100, 200), walk(0, 100, 200).reversed())) {
            val movement = assertIs<Movement.Towards>(of(fixes))
            assertEquals(NORTH_EAST, movement.directionDeg, absoluteTolerance = 0.5)
            assertEquals(6.0, movement.speedKmh, absoluteTolerance = 0.1)
        }
    }

    @Test
    fun `with two positions it says nothing`() {
        assertNull(of(emptyList()))
        assertNull(of(walk(0, 100)))
    }

    @Test
    fun `it is still while it moves less than the error of its GPS`() {
        assertEquals(Movement.Still, of(walk(0, 6, 3)))
        assertEquals(Movement.Still, of(walk(0, 0, 0)))
        // With a bad GPS, 100 metres are also nothing.
        assertEquals(Movement.Still, of(walk(0, 50, 60).map { it.copy(pdop = 8.0) }))
        assertIs<Movement.Towards>(of(walk(0, 50, 60).map { it.copy(pdop = 2.0) }))
    }

    @Test
    fun `it is that of the end, although now it is a long time ago`() {
        val before = walk(0, 0, 0, 0, 0, 0, 0)
        val after =
            walk(
                0,
                100,
                200,
            ).map { it.copy(fixTime = it.fixTime + 20.minutes, rxTime = it.rxTime + 20.minutes) }
        assertEquals(6.0, assertIs<Movement.Towards>(of(before + after)).speedKmh, absoluteTolerance = 0.1)
        assertNull(of(before + after.drop(1)))
    }

    @Test
    fun `an impossible jump and the node database do not count`() {
        val jump = Samples.fix(3).copy(position = Geodesy.destination(Samples.PLACE, 180.0, 5_000.0))
        assertEquals(NORTH_EAST, assertIs<Movement.Towards>(of(walk(0, 100, 200) + jump)).directionDeg, 0.5)
        assertNull(of(walk(0, 100, 200).map { it.copy(source = PositionSource.NODEDB) }))
    }

    private companion object {
        const val NORTH_EAST = 45.0
    }
}
