package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class KnownWayTest {
    /** [toEastM] metres from the start, after [time]. */
    private fun at(
        time: Duration,
        toEastM: Double,
    ): PositionFix {
        val moment = Samples.START + time
        val place = Geodesy.destination(Samples.PLACE, 90.0, toEastM)
        return Samples.fix(minute = 0).copy(position = place, fixTime = moment, rxTime = moment)
    }

    private fun partsOf(fixes: List<PositionFix>) = Trails.RULES.knownPartsOf(fixes, AppSettings.DEFAULT)

    @Test
    fun `a way is cut where nobody knows it`() {
        val before = listOf(at(0.minutes, 0.0), at(1.minutes, 100.0))
        val after = listOf(at(30.minutes, 2_000.0), at(31.minutes, 2_100.0))
        val wrong = at(90.seconds, 90_000.0)
        assertEquals(listOf(before, after), partsOf(after + wrong + before))
        assertEquals(emptyList(), partsOf(emptyList()))
        assertEquals(listOf(before.take(1)), partsOf(before.take(1)))
    }

    @Test
    fun `a position with little accuracy is not part of the way`() {
        val way = listOf(at(0.minutes, 0.0), at(1.minutes, 100.0), at(2.minutes, 200.0))
        // 25 times the 5 metres of pos.uereM.
        val poor = listOf(way[0], way[1].copy(pdop = 25.0), way[2])
        assertEquals(listOf(listOf(way[0], way[2])), partsOf(poor))
        assertEquals(emptyList(), partsOf(way.map { it.copy(precisionBits = 13) }))
    }

    @Test
    fun `the pace of the tracker says what a gap is`() {
        // A slow tracker is not full of gaps.
        assertEquals(1, partsOf((0..3).map { at((it * 15).minutes, it * 100.0) }).size)
        // One that was fast for a while, because somebody looked for the animal, is not full of them later.
        val fast = (0..100).map { at((it * 10).seconds, it * 20.0) }
        val normal = (1..5).map { at(1_000.seconds + it.minutes, 2_000.0 + it * 50.0) }
        assertEquals(1, partsOf(fast + normal).size)
    }
}
