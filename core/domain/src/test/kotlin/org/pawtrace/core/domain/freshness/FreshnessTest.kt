package org.pawtrace.core.domain.freshness

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FreshnessTest {
    private val clock = FakeClock()
    private val global = AppSettings.DEFAULT
    private val subject = subjectWith()

    private fun subjectWith(overrides: SubjectOverrides = SubjectOverrides()) =
        EffectiveSubjectSettings(overrides, species = null, global)

    private fun fix(
        fixTime: Instant = clock.now(),
        rxTime: Instant = fixTime,
        source: PositionSource = PositionSource.RADIO,
        timeApproximate: Boolean = false,
    ) = PositionFix(NodeNum(1), LatLonE7(1, 1), fixTime, rxTime, source, timeApproximate)

    private fun fixesEvery(
        interval: Duration,
        count: Int = 10,
        source: PositionSource = PositionSource.RADIO,
    ) = List(count) { fix(clock.now() - interval * it, source = source) }

    private fun thresholdsFor(
        interval: Duration,
        settings: EffectiveSubjectSettings = subject,
    ) = FreshnessThresholds.of(interval, settings, global)

    private fun stateAfter(
        silence: Duration,
        latest: PositionFix,
        thresholds: FreshnessThresholds,
        lost: Boolean = false,
    ): Freshness {
        clock.advanceBy(silence)
        return FreshnessCalculator.compute(latest, thresholds, clock.now(), lost)
    }

    @Test
    fun `a subject without positions has no data until the first one arrives`() {
        val thresholds = thresholdsFor(60.seconds)
        assertEquals(Freshness.NO_DATA, FreshnessCalculator.compute(null, thresholds, clock.now()))
        assertEquals(Freshness.LIVE, FreshnessCalculator.compute(fix(), thresholds, clock.now()))
    }

    @Test
    fun `silence goes through delayed and stale, and a new position recovers`() {
        val thresholds = thresholdsFor(60.seconds)
        assertEquals(FreshnessThresholds(90.seconds, 5.minutes, 15.minutes), thresholds)

        val latest = fix()
        assertEquals(Freshness.LIVE, stateAfter(90.seconds, latest, thresholds))
        assertEquals(Freshness.DELAYED, stateAfter(1.seconds, latest, thresholds))
        assertEquals(Freshness.LIVE, FreshnessCalculator.compute(fix(), thresholds, clock.now()))
        assertEquals(Freshness.DELAYED, stateAfter(5.minutes - 91.seconds, latest, thresholds))
        assertEquals(Freshness.STALE, stateAfter(1.seconds, latest, thresholds))
        // Age alone never means lost (REV-06).
        assertEquals(Freshness.STALE, stateAfter(24.hours, latest, thresholds))
        assertEquals(Freshness.LIVE, FreshnessCalculator.compute(fix(), thresholds, clock.now()))
    }

    @Test
    fun `lost comes only from outside and ends when its cause ends`() {
        val thresholds = thresholdsFor(60.seconds)
        val latest = fix()
        assertEquals(Freshness.LOST, stateAfter(Duration.ZERO, latest, thresholds, lost = true))
        assertEquals(Freshness.LOST, stateAfter(1.hours, latest, thresholds, lost = true))
        assertEquals(Freshness.STALE, stateAfter(Duration.ZERO, latest, thresholds, lost = false))
        assertEquals(Freshness.LIVE, FreshnessCalculator.compute(fix(), thresholds, clock.now(), lost = false))
        assertEquals(Freshness.LOST, FreshnessCalculator.compute(null, thresholds, clock.now(), lost = true))
    }

    @Test
    fun `an approximate time counts from the reception`() {
        val old = clock.now() - 3.hours
        val approximate = fix(timeApproximate = true)
        val exact = fix(fixTime = old, rxTime = clock.now())
        val thresholds = thresholdsFor(60.seconds)
        assertEquals(Freshness.LIVE, FreshnessCalculator.compute(approximate, thresholds, clock.now()))
        assertEquals(Freshness.STALE, FreshnessCalculator.compute(exact, thresholds, clock.now()))
        assertEquals(3.hours, FreshnessCalculator.age(exact, clock.now()))
    }

    @Test
    fun `a time in the future has no age`() {
        val ahead = fix(fixTime = clock.now() + 20.seconds)
        assertEquals(Duration.ZERO, FreshnessCalculator.age(ahead, clock.now()))
    }

    @Test
    fun `a position of the node database is never live`() {
        val latest = fix(source = PositionSource.NODEDB)
        val thresholds = thresholdsFor(60.seconds)
        assertEquals(Freshness.DELAYED, stateAfter(Duration.ZERO, latest, thresholds))
        assertEquals(Freshness.STALE, stateAfter(1.hours, latest, thresholds))
    }

    @Test
    fun `a factory collar at rest is not stale while it keeps its pace`() {
        val interval = EffectiveIntervalResolver.resolve(null, fixesEvery(15.minutes), subject, global)
        assertEquals(15.minutes, interval)
        val latest = fix()
        assertEquals(Freshness.LIVE, stateAfter(15.minutes, latest, thresholdsFor(interval)))
        // One lost packet.
        assertEquals(Freshness.DELAYED, stateAfter(15.minutes, latest, thresholdsFor(interval)))
    }

    @Test
    fun `the pace of a new collar is not known until it has sent enough positions`() {
        fun paceOf(
            fixes: List<PositionFix>,
            overrides: SubjectOverrides = SubjectOverrides(),
        ) = EffectiveIntervalResolver.paceOf(null, fixes, subjectWith(overrides), global)
        assertEquals(Pace(60.seconds, isKnown = false), paceOf(emptyList()))
        assertEquals(Pace(15.minutes, isKnown = true), paceOf(fixesEvery(15.minutes)))
        // Unless the user says it.
        assertEquals(Pace(45.seconds, isKnown = true), paceOf(emptyList(), SubjectOverrides(expectedIntervalSec = 45)))
    }

    @Test
    fun `a collar in search mode is delayed in less than a minute and stale soon after`() {
        val interval = EffectiveIntervalResolver.resolve(15.seconds, fixesEvery(60.seconds), subject, global)
        assertEquals(15.seconds, interval)
        val latest = fix()
        assertEquals(Freshness.DELAYED, stateAfter(23.seconds, latest, thresholdsFor(interval)))
        assertEquals(Freshness.STALE, stateAfter(53.seconds, latest, thresholdsFor(interval)))
    }

    @Test
    fun `fast collars keep the minimum thresholds`() {
        assertEquals(FreshnessThresholds(7.5.seconds, 60.seconds, 180.seconds), thresholdsFor(5.seconds))
    }

    @Test
    fun `thresholds use the values of the subject and never cross`() {
        val patient = subjectWith(SubjectOverrides(staleAfterIntervals = 10, lostAfterIntervals = 4))
        assertEquals(FreshnessThresholds(90.seconds, 10.minutes, 10.minutes), thresholdsFor(60.seconds, patient))
    }

    @Test
    fun `without a confirmed profile the observed pace needs enough receptions`() {
        fun resolve(fixes: List<PositionFix>) = EffectiveIntervalResolver.resolve(null, fixes, subject, global)
        assertEquals(60.seconds, resolve(emptyList()))
        assertEquals(60.seconds, resolve(fixesEvery(15.minutes, count = 9)))
        assertEquals(60.seconds, resolve(fixesEvery(15.minutes, source = PositionSource.NODEDB)))
        // All received at once, for example after a reconnection: that is not a pace.
        assertEquals(60.seconds, resolve(fixesEvery(Duration.ZERO)))
        // Lost packets and old positions do not change the median.
        val gaps = fixesEvery(30.seconds, count = 8) + List(2) { fix(clock.now() - 1.hours * (it + 1)) }
        assertEquals(30.seconds, resolve(gaps.shuffled()))
        assertEquals(30.seconds, resolve(fixesEvery(30.seconds) + fix(clock.now() - 24.hours)))
    }

    @Test
    fun `the ticker follows the clock and the setting`() =
        runTest {
            val start = clock.now()
            val settings = MutableStateFlow(global)
            val ticks = mutableListOf<Duration>()
            val virtual = Clock { start + testScheduler.currentTime.milliseconds }
            val job = launch { FreshnessTicker(virtual, settings).ticks.collect { ticks += it - start } }
            advanceTimeBy(20.seconds)
            runCurrent()
            assertEquals(listOf(0.seconds, 10.seconds, 20.seconds), ticks)

            settings.value = assertNotNull(global.with(Defaults.FRESH_TICK_SEC, 1).getOrNull())
            advanceTimeBy(2.seconds)
            runCurrent()
            assertEquals(listOf(20.seconds, 21.seconds, 22.seconds), ticks.takeLast(3))
            job.cancel()
        }
}
