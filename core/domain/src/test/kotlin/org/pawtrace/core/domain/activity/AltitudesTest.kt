package org.pawtrace.core.domain.activity

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.activity.Trails.at
import org.pawtrace.core.domain.activity.Trails.statsOf
import org.pawtrace.core.domain.activity.Trails.walk
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ElevationSource
import org.pawtrace.core.testing.fake.FakeTerrain
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

/** Step 9 of SDD §10.6: `stats.elevationSource`. */
class AltitudesTest {
    private fun settingsWith(source: ElevationSource) =
        assertNotNull(AppSettings.DEFAULT.with(Defaults.STATS_ELEVATION_SOURCE, source).getOrNull())

    private fun climbOf(
        points: List<TrackPoint>,
        source: ElevationSource,
    ) = statsOf(points, rules = Trails.rulesWith(settingsWith(source))).climb

    /** The GPS says 40 metres more than there is, and it is wrong by up to 15. */
    private val random = Random(3)
    private val hill =
        walk {
            val ground = 1_000.0 + 300 * (it / 1.hours)
            at(it, eastM = 4_000 * (it / 1.hours), altitudeM = ground + 40 + random.nextDouble(-15.0, 15.0))
                .copy(groundM = ground)
        }

    @Test
    fun `the relief maps are better than the GPS, if they cover all the way`() {
        val ground = Climb(gainM = 300.0, lossM = 0.0, lowestM = 1_000.0, highestM = 1_300.0)
        assertEquals(ground, climbOf(hill, ElevationSource.AUTOMATIC))
        assertEquals(ground, climbOf(hill, ElevationSource.ELEVATION_MODEL))
        val gps = assertNotNull(climbOf(hill, ElevationSource.GPS))
        assertEquals(gps, climbOf(hill.map { it.copy(groundM = null) }, ElevationSource.AUTOMATIC))
        assertEquals(1_040.0, gps.lowestM, 16.0)
    }

    @Test
    fun `both are never mixed`() {
        val edge = hill.mapIndexed { index, point -> if (index < 20) point.copy(groundM = null) else point }
        assertEquals(climbOf(hill, ElevationSource.GPS), climbOf(edge, ElevationSource.AUTOMATIC))
        assertEquals(1_025.0, assertNotNull(climbOf(edge, ElevationSource.ELEVATION_MODEL)).lowestM, 1.0)
        // The collar may not send altitudes at all.
        val silent = edge.map { it.copy(altitudeM = null) }
        assertEquals(1_025.0, assertNotNull(climbOf(silent, ElevationSource.AUTOMATIC)).lowestM, 1.0)
        assertNull(climbOf(silent, ElevationSource.GPS))
    }

    @Test
    fun `nobody asks for the ground if the user prefers the GPS`() =
        runTest {
            var questions = 0
            val terrain =
                FakeTerrain {
                    questions++
                    1_234.0
                }
            val points = hill.take(3)
            assertEquals(points, points.over(terrain, settingsWith(ElevationSource.GPS)))
            assertEquals(0, questions)
            val known = points.over(terrain, settingsWith(ElevationSource.AUTOMATIC))
            assertEquals(points.map { it.copy(groundM = 1_234.0) }, known)
        }
}
