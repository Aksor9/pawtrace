package org.pawtrace.core.domain.activity

import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.activity.Trails.RULES
import org.pawtrace.core.domain.activity.Trails.START
import org.pawtrace.core.domain.activity.Trails.at
import org.pawtrace.core.domain.activity.Trails.rulesWith
import org.pawtrace.core.domain.activity.Trails.statsOf
import org.pawtrace.core.domain.activity.Trails.walk
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ElevationSource
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

class ActivityRouteTest {
    private fun routeOf(
        points: List<TrackPoint>,
        during: Duration = 1.hours,
        rules: ActivityRules = RULES,
    ) = ActivityRoute.of(points, rules, START..START + during)

    /** To the east at 6 km/h. */
    private val steady = walk { at(it, eastM = it.toDouble(DurationUnit.SECONDS) / 0.6) }

    @Test
    fun `it says the same as the figures`() {
        val sources = ElevationSource.entries.map { AppSettings.DEFAULT.with(Defaults.STATS_ELEVATION_SOURCE, it) }
        repeat(300) { seed ->
            val points = Trails.random(Random(seed))
            val rules = rulesWith(assertNotNull(sources[seed % sources.size].getOrNull()))
            val stats = statsOf(points, during = 12.hours, rules = rules)
            val route = routeOf(points.shuffled(Random(seed)), during = 12.hours, rules)
            val all = route.points
            assertEquals(stats.quality.fixes, all.size, "Seed $seed")
            assertEquals(stats.quality.gaps, (route.legs.size - 1).coerceAtLeast(0), "Seed $seed")
            assertEquals(stats.distanceM, all.lastOrNull()?.distanceM ?: 0.0, "Seed $seed")
            assertEquals(stats.climb?.lowestM, all.mapNotNull { it.altitudeM }.minOrNull(), "Seed $seed")
            assertEquals(stats.climb?.highestM, all.mapNotNull { it.altitudeM }.maxOrNull(), "Seed $seed")
            assertEquals(stats.maxSpeedKmh ?: 0.0, all.mapNotNull { it.speedKmh }.maxOrNull() ?: 0.0, 1e-9)
            assertEquals(all.sortedBy { it.distanceM }.map { it.time }, all.map { it.time }, "Seed $seed")
        }
    }

    @Test
    fun `the splits are all of the way, and all of the time that is known`() {
        repeat(300) { seed ->
            val points = Trails.random(Random(seed))
            val stats = statsOf(points, during = 12.hours)
            val splits = routeOf(points, during = 12.hours).splits(lengthM = 100.0)
            assertTrue(splits.dropLast(1).all { it.distanceM == 100.0 }, "Seed $seed")
            assertEquals(stats.distanceM, splits.sumOf { it.distanceM }, 1e-6, "Seed $seed")
            val time = splits.fold(Duration.ZERO) { sum, split -> sum + split.duration }
            if (stats.distanceM % 100 > 0) {
                val known = stats.duration - stats.quality.gapTime
                assertTrue((known - time).absoluteValue < 1.seconds, "Seed $seed: $time instead of $known")
            }
        }
    }

    @Test
    fun `each kilometre has its time`() {
        // The first half hour at 6 km/h, and the second one at 3 km/h.
        val slower =
            walk {
                val hours = it.toDouble(DurationUnit.HOURS)
                at(it, eastM = if (hours < 0.5) hours * 6_000 else 3_000 + (hours - 0.5) * 3_000)
            }
        val splits = routeOf(slower).splits(lengthM = 1_000.0)
        assertEquals(listOf(10, 10, 10, 20, 10), splits.map { it.duration.toDouble(DurationUnit.MINUTES).toRounded() })
        assertEquals(500.0, splits.last().distanceM, 1.0)
        assertEquals(emptyList(), ActivityRoute().splits(lengthM = 1_000.0))
    }

    private fun Double.toRounded() = Math.round(this).toInt()

    @Test
    fun `a gap starts another leg, which adds nothing`() {
        val route = routeOf(steady.filterNot { it.time > START + 20.minutes && it.time < START + 40.minutes })
        assertEquals(2, route.legs.size)
        val (before, after) = route.legs
        assertEquals(START + 20.minutes, before.last().time)
        assertEquals(START + 40.minutes, after.first().time)
        assertEquals(before.last().distanceM, after.first().distanceM)
        assertEquals(2_000.0, before.last().distanceM, 1.0)
        assertEquals(4, route.splits(lengthM = 1_000.0).size)
    }

    @Test
    fun `who rests has no speed, and neither the rest nor the start of the way change the others`() {
        // It walks for 10 min, rests for 20 min and goes on.
        val route =
            routeOf(
                walk {
                    val moving =
                        if (it <
                            10.minutes
                        ) {
                            it
                        } else {
                            10.minutes + (it - 30.minutes).coerceAtLeast(Duration.ZERO)
                        }
                    at(it, eastM = moving.toDouble(DurationUnit.SECONDS) / 0.6)
                },
            )
        val speeds = route.points.associate { it.time - START to assertNotNull(it.speedKmh) }
        listOf(0, 5, 9, 32, 50, 60).forEach { assertEquals(6.0, speeds.getValue(it.minutes), 0.01, "Minute $it") }
        listOf(11, 20, 29).forEach { assertTrue(speeds.getValue(it.minutes) < 0.2, "Minute $it") }
    }

    @Test
    fun `an animal that rests until the end has no speed there`() {
        val route = routeOf(walk { at(it, eastM = minOf(it, 10.minutes).toDouble(DurationUnit.SECONDS) / 0.6) })
        assertEquals(0.0, route.points.last().speedKmh)
        assertEquals(6.0, assertNotNull(route.points[20].speedKmh), 0.01)
        assertEquals(1_000.0, route.points.last().distanceM, 1.0)
        val still = routeOf(walk { at(it) })
        assertTrue(still.points.all { it.speedKmh == 0.0 && it.distanceM == 0.0 })
    }

    @Test
    fun `with a single position nobody knows the speed`() {
        val only = routeOf(listOf(at(1.minutes))).points.single()
        assertNull(only.speedKmh)
        assertNull(only.altitudeM)
        assertEquals(emptyList(), routeOf(emptyList()).legs)
        assertEquals(emptyList(), routeOf(listOf(at(2.hours))).points)
    }
}
