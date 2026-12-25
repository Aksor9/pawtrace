package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.activity.Trails.at
import org.pawtrace.core.domain.activity.Trails.pathOf
import org.pawtrace.core.domain.activity.Trails.statsOf
import org.pawtrace.core.domain.activity.Trails.walk
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

class ActivityTimeTest {
    private fun place(
        time: Duration,
        reachM: Double,
    ): TrackPoint {
        val seconds = time.toDouble(DurationUnit.SECONDS)
        return at(time, seconds * 0.9, reachM * sin(seconds / 90), altitudeM = 1_500 + 300 * sin(seconds / 3_000))
    }

    /** RF-EST-06, without the time to read them. */
    @Test
    fun `the routes of ten hours are ready at once`() {
        val way = walk(10.hours, every = 5.seconds) { place(it, reachM = 60.0) }
        val times =
            List(3) { measureTime { ActivityRoute.of(way, Trails.RULES, Trails.START..Trails.START + 10.hours) } }
        println("The route of ten hours: ${times.min()}")
        assertTrue(times.min() < 200.milliseconds, "It took ${times.min()}")
    }

    /** S12-T03. A phone is slower than this computer, so there has to be a lot of room. */
    @Test
    fun `ten hours of five animals are computed at once`() {
        val animals = List(5) { index -> walk(10.hours, every = 15.seconds) { place(it, reachM = 60.0 + index) } }
        val user = walk(10.hours, every = 10.seconds) { place(it, reachM = 20.0) }
        // The fastest one, because other tests run at the same time.
        val runs =
            List(3) {
                measureTimedValue {
                    val path = pathOf(user)
                    animals.map { ActivityStats.of(it, path, Trails.RULES, Trails.START..Trails.START + 10.hours) }
                }
            }
        val (stats, time) = runs.minBy { it.duration }
        assertEquals(statsOf(animals[0], user, during = 10.hours), stats[0])
        println("Ten hours of five animals: $time")
        assertTrue(time < 1.seconds, "It took $time")
    }
}
