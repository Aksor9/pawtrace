package org.pawtrace.core.domain.outing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.activity.ActivityRules
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.TrackPoint
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** RF-EST-04. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserTrackRecorderTest {
    private val bench = OutingBench()
    private val track = InMemoryUserTrackRepository(bench.outings)
    private val logger = MaskingLogger(SecretMasker()) {}

    private fun TestScope.record() =
        backgroundScope
            .launch {
                with(bench) { UserTrackRecorder(outings, track, locator, settings, logger) }.run()
            }.also { runCurrent() }

    private suspend fun TestScope.walkTo(
        toEastM: Double,
        after: Int = 10,
    ) {
        bench.clock.advanceBy(after.seconds)
        val place = Geodesy.destination(Samples.PLACE, bearingDeg = 90.0, toEastM)
        bench.phone.deliver(UserLocation(place, bench.clock.now(), accuracyM = 5.0, altitudeM = 1_200.0))
        runCurrent()
    }

    /** The seconds from the start of the outing. */
    private suspend fun moments() =
        track.ofOuting(bench.outing.id).first().map { (it.time - Samples.START).inWholeSeconds.toInt() }

    @Test
    fun `it stores where the user goes, but only during the outing`() =
        runTest {
            record()
            assertFalse(bench.phone.isOn)
            bench.outings.start(bench.outing)
            runCurrent()
            assertTrue(bench.phone.isOn)
            listOf(0.0, 15.0, 30.0).forEach { walkTo(it) }
            assertEquals(listOf(10, 20, 30), moments())
            val first = track.ofOuting(bench.outing.id).first().first()
            assertEquals(listOf(5.0, 1_200.0), listOf(first.accuracyM, first.altitudeM))
            bench.outings.finish(bench.outing.id, bench.clock.now())
            runCurrent()
            assertFalse(bench.phone.isOn)
        }

    @Test
    fun `a rest has fewer points, but it is not a gap`() =
        runTest {
            record()
            bench.outings.start(bench.outing)
            runCurrent()
            repeat(30) { walkTo(toEastM = it % 2 * 3.0) }
            assertEquals((10..290 step 20).toList(), moments())
            val points =
                track.ofOuting(bench.outing.id).first().map { TrackPoint(it.time, it.position, it.altitudeM) }
            val period = Samples.START..Samples.START + 5.minutes
            val stats = ActivityStats.of(points, null, ActivityRules.ofUser(AppSettings.DEFAULT), period)
            assertEquals(0 to 0.0, stats.quality.gaps to stats.distanceM)
        }

    @Test
    fun `the same place again says nothing new`() =
        runTest {
            record()
            bench.outings.start(bench.outing)
            runCurrent()
            walkTo(0.0)
            // The GPS does not answer, and the locator only says that the last place is older.
            repeat(6) {
                bench.clock.advanceBy(5.seconds)
                runCurrent()
            }
            assertEquals(listOf(10), moments())
            walkTo(2.0)
            assertEquals(listOf(10, 50), moments())
        }

    @Test
    fun `it goes on after the death of the app`() =
        runTest {
            val first = record()
            bench.outings.start(bench.outing)
            runCurrent()
            listOf(0.0, 15.0).forEach { walkTo(it) }
            first.cancelAndJoin()
            record()
            walkTo(17.0, after = 5)
            assertEquals(listOf(10, 20), moments(), "They are still in the same place")
            walkTo(40.0, after = 5)
            assertEquals(listOf(10, 20, 30), moments())
        }
}
