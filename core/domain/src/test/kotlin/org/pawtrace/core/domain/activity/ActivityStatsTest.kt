package org.pawtrace.core.domain.activity

import org.junit.jupiter.api.Test
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.activity.Trails.START
import org.pawtrace.core.domain.activity.Trails.at
import org.pawtrace.core.domain.activity.Trails.rulesWith
import org.pawtrace.core.domain.activity.Trails.statsOf
import org.pawtrace.core.domain.activity.Trails.walk
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** Ways whose result is known (RF-EST-01 to RF-EST-03). */
class ActivityStatsTest {
    private val global = AppSettings.DEFAULT

    private fun Duration.atKmh(speed: Double) = speed * 1000 * toDouble(DurationUnit.HOURS)

    private fun assertNear(
        expected: Double,
        actual: Double?,
        within: Double,
    ) = assertTrue(abs(assertNotNull(actual) - expected) <= expected * within, "Expected $expected, was $actual")

    private fun assertDistance(
        expectedM: Double,
        stats: ActivityStats,
    ) = assertNear(expectedM, stats.distanceM, within = 0.02)

    @Test
    fun `a straight line`() {
        val stats = statsOf(walk { at(it, eastM = it.atKmh(6.0)) })
        assertDistance(6_000.0, stats)
        assertEquals(1.hours, stats.duration)
        assertEquals(1.hours, stats.movingTime)
        assertNear(6.0, stats.averageSpeedKmh, within = 0.02)
        assertNear(6.0, stats.movingSpeedKmh, within = 0.02)
        assertNear(6.0, stats.maxSpeedKmh, within = 0.02)
        assertNull(stats.climb)
        assertEquals(DataQuality(241, 15.seconds, 0, Duration.ZERO, 100, QualityLevel.HIGH), stats.quality)
    }

    @Test
    fun `a circle`() {
        val radiusM = 500.0
        val stats =
            statsOf(
                walk { time ->
                    val turned = 2 * PI * (time / 1.hours)
                    at(time, eastM = radiusM * sin(turned), northM = radiusM * cos(turned))
                },
            )
        assertDistance(2 * PI * radiusM, stats)
    }

    @Test
    fun `a zigzag`() {
        // Two minutes to each side, at 6 km/h, and always to the north.
        val stats =
            statsOf(
                walk { time ->
                    val turns = time / 2.minutes
                    val side = abs(turns % 2 - 1)
                    at(time, eastM = side * 2.minutes.atKmh(6.0) * 0.6, northM = time.atKmh(6.0) * 0.8)
                },
            )
        assertDistance(6_000.0, stats)
    }

    @Test
    fun `a slope without steps, up and down`() {
        val up = walk { at(it, eastM = it.atKmh(4.0), altitudeM = 1_000.0 + 300 * (it / 1.hours)) }
        val climb = assertNotNull(statsOf(up).climb)
        assertNear(300.0, climb.gainM, within = 0.05)
        assertEquals(0.0, climb.lossM)
        assertEquals(1_000.0 to 1_300.0, climb.lowestM to climb.highestM)

        val twoHills =
            walk { at(it, eastM = it.atKmh(4.0), altitudeM = 1_000.0 + 200 * abs(sin(2 * PI * (it / 1.hours)))) }
        val hills = assertNotNull(statsOf(twoHills).climb)
        assertNear(400.0, hills.gainM, within = 0.05)
        assertNear(400.0, hills.lossM, within = 0.05)
    }

    @Test
    fun `the altitude of a GPS does not make a flat way go up`() {
        val random = Random(7)
        val noise = walk { at(it, eastM = it.atKmh(4.0), altitudeM = 1_000.0 + random.nextDouble(-4.0, 4.0)) }
        val climb = assertNotNull(statsOf(noise).climb)
        assertTrue(climb.gainM < 100 && climb.lossM < 100, "$climb")
        val peak = noise.mapIndexed { index, point -> if (index == 100) point.copy(altitudeM = 1_900.0) else point }
        assertTrue(assertNotNull(statsOf(peak).climb).highestM < 1_004)
    }

    /** RF-EST-02. */
    @Test
    fun `an animal at rest does not walk, however wrong its GPS is`() {
        val random = Random(3)
        val stats =
            statsOf(
                walk(during = 30.minutes) { at(it, random.nextDouble(-3.5, 3.5), random.nextDouble(-3.5, 3.5)) },
                during = 30.minutes,
            )
        assertEquals(0.0, stats.distanceM)
        assertEquals(Duration.ZERO, stats.movingTime)
        assertNull(stats.movingSpeedKmh)
        assertNull(stats.maxSpeedKmh)
        assertEquals(100, stats.quality.coveragePct)
    }

    /** RF-EST-02. */
    @Test
    fun `a position 5 km away changes nothing`() {
        val way = walk { at(it, eastM = it.atKmh(6.0)) }
        listOf(0, 100, way.lastIndex).forEach { index ->
            val wrong = way.toMutableList()
            wrong[index] = wrong[index].copy(position = at(0.seconds, northM = 5_000.0).position)
            val stats = statsOf(wrong)
            // If it is the first one, the others look impossible until there has been time to come back from it.
            assertTrue(stats.distanceM in (if (index == 0) 5_300.0 else 5_900.0)..6_050.0, "$index: $stats")
            assertNear(6.0, stats.maxSpeedKmh, within = 0.02)
        }
    }

    /** RF-EST-03. */
    @Test
    fun `a long gap adds nothing, and says so`() {
        val way = walk { at(it, eastM = it.atKmh(6.0), altitudeM = 1_000.0 + 600 * (it / 1.hours)) }
        val lost = way.filter { it.time - START !in 20.minutes..40.minutes }
        val stats = statsOf(lost)
        val gap = 20.minutes + 30.seconds
        assertNear((1.hours - gap).atKmh(6.0), stats.distanceM, within = 0.02)
        assertEquals(1.hours, stats.duration)
        assertEquals(1.hours - gap, stats.movingTime)
        assertNear(6.0, stats.averageSpeedKmh, within = 0.02)
        assertNear(600 * ((1.hours - gap) / 1.hours), stats.climb?.gainM, within = 0.05)
        assertEquals(1 to gap, stats.quality.gaps to stats.quality.gapTime)
        assertEquals(66, stats.quality.coveragePct)
        assertEquals(QualityLevel.MEDIUM, stats.quality.level)
    }

    @Test
    fun `the pace of the tracker says what a gap is`() {
        // A slow tracker is not full of gaps.
        val slow = statsOf(walk(every = 15.minutes) { at(it, eastM = it.atKmh(3.0)) })
        assertDistance(3_000.0, slow)
        // One that was fast for a while, because somebody looked for the animal, is not full of them later.
        val search = walk(during = 30.minutes, every = 5.seconds) { at(it, eastM = it.atKmh(3.0)) }
        val normal =
            walk(during = 29.minutes, every = 1.minutes) { at(it + 31.minutes, eastM = (it + 31.minutes).atKmh(3.0)) }
        assertDistance(3_000.0, statsOf(search + normal))
    }

    @Test
    fun `it knows when somebody moves and when they rest`() {
        // Ten minutes at 4 km/h, twenty of rest and ten more at 8 km/h.
        val first = 10.minutes.atKmh(4.0)
        val stats =
            statsOf(
                walk(during = 40.minutes) { time ->
                    val run = (time - 30.minutes).coerceAtLeast(Duration.ZERO).atKmh(8.0)
                    at(time, eastM = minOf(time.atKmh(4.0), first) + run)
                },
            )
        assertDistance(2_000.0, stats)
        assertNear(20.0, stats.movingTime.toDouble(DurationUnit.MINUTES), within = 0.02)
        assertNear(6.0, stats.movingSpeedKmh, within = 0.02)
        assertNear(3.0, stats.averageSpeedKmh, within = 0.02)
        assertNear(8.0, stats.maxSpeedKmh, within = 0.02)
        assertEquals(67, stats.quality.coveragePct, "The outing took longer")
    }

    @Test
    fun `who walks slowly also moves`() {
        // 8 m between two positions, which could be an error of the GPS.
        val stats = statsOf(walk { at(it, eastM = it.atKmh(2.0)) })
        assertDistance(2_000.0, stats)
        assertNear(60.0, stats.movingTime.toDouble(DurationUnit.MINUTES), within = 0.02)
        assertNear(2.0, stats.maxSpeedKmh, within = 0.02)
    }

    @Test
    fun `one step alone is not the highest speed`() {
        val way = walk { at(it, eastM = it.atKmh(6.0)) }
        // 100 m to a side and back: 24 km/h.
        val wrong = way.toMutableList()
        wrong[50] = at(wrong[50].time - START, eastM = (wrong[50].time - START).atKmh(6.0), northM = 100.0)
        assertTrue(assertNotNull(statsOf(wrong).maxSpeedKmh) in 15.0..20.0)
        val rough = rulesWith(assertNotNull(global.with(Defaults.STATS_SPEED_SMOOTHING_FIXES, 1).getOrNull()))
        assertTrue(assertNotNull(statsOf(wrong, rules = rough).maxSpeedKmh) > 24.0)
        // With two positions there is nothing better.
        assertNear(6.0, statsOf(way.take(2)).maxSpeedKmh, within = 0.02)
    }

    @Test
    fun `how far from the user, who was also walking`() {
        // The user goes to the south and the animal to the north, and the phone does not measure at the same time.
        val animal = walk { at(it, northM = it.atKmh(3.0)) }
        val user = walk(every = 10.seconds) { at(it, northM = -it.atKmh(3.0)) }
        assertNear(6_000.0, statsOf(animal, user).farthestM, within = 0.01)
        // 7.5 s are 12.5 m for both.
        val between = listOf(at(607.5.seconds, northM = 0.0))
        assertNear(506.25, statsOf(between, user).farthestM, within = 0.001)
    }

    @Test
    fun `without the user nobody knows how far it was`() {
        val animal = walk { at(it, northM = it.atKmh(3.0)) }
        assertNull(statsOf(animal).farthestM)
        assertNull(statsOf(animal, emptyList()).farthestM)
        // Their track ends at minute 10, and it is good for a little longer. After that, the animal went farther.
        val user = walk(during = 10.minutes, every = 10.seconds) { at(it) }
        assertNear((10.minutes + 30.seconds).atKmh(3.0), statsOf(animal, user).farthestM, within = 0.001)
        // And in a gap of the user nobody knows it either.
        val lost = user + walk(during = 10.minutes, every = 10.seconds) { at(it + 50.minutes, northM = 2_500.0) }
        assertNear((10.minutes).atKmh(3.0), statsOf(animal, lost).farthestM, within = 0.001)
    }

    @Test
    fun `only what happened in the outing counts`() {
        val way = walk(during = 3.hours) { at(it, eastM = it.atKmh(6.0)) }
        val stats = ActivityStats.of(way.reversed(), null, Trails.RULES, START + 1.hours..START + 2.hours)
        assertDistance(6_000.0, stats)
        assertEquals(241, stats.quality.fixes)
        assertEquals(100, stats.quality.coveragePct)
    }

    @Test
    fun `with almost nothing it does not invent anything`() {
        assertEquals(ActivityStats(), statsOf(emptyList()))
        assertNull(statsOf(emptyList()).averageSpeedKmh)
        assertEquals(ActivityStats(quality = DataQuality(fixes = 1)), statsOf(listOf(at(1.minutes))))
    }

    @Test
    fun `the quality says how much to trust`() {
        fun levelOf(
            every: Duration,
            until: Duration = 1.hours,
        ) = statsOf(walk(until, every) { at(it, eastM = it.atKmh(3.0)) }).quality.level
        assertEquals(QualityLevel.HIGH, levelOf(every = 30.seconds))
        assertEquals(QualityLevel.MEDIUM, levelOf(every = 1.minutes))
        assertEquals(QualityLevel.LOW, levelOf(every = 6.minutes))
        assertEquals(QualityLevel.MEDIUM, levelOf(every = 30.seconds, until = 40.minutes))
        assertEquals(QualityLevel.LOW, levelOf(every = 30.seconds, until = 30.minutes))
    }
}
