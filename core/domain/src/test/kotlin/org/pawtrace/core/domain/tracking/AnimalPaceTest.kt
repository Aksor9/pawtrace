package org.pawtrace.core.domain.tracking

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** How often an animal is expected to be heard, when its collar changes. */
class AnimalPaceTest {
    private val global = AppSettings.DEFAULT
    private val change = Samples.START + 60.minutes
    private val search =
        IntervalState(
            node = Samples.NODE,
            profile = IntervalProfile.SEARCH,
            requested = TrackerIntervals(15, 5),
            requestedAt = change,
            status = IntervalStatus.CONFIRMED,
            confirmedAt = change,
        )
    private val normal = search.copy(profile = IntervalProfile.NORMAL, requested = TrackerIntervals(120, 30))

    /** Positions until the change, and [after] it. */
    private fun paceOf(
        state: IntervalState?,
        before: Duration,
        after: List<Duration> = emptyList(),
    ): Pace {
        val times = List(20) { change - before * (it + 1) } + after.map { change + it }
        val fixes = times.map { Samples.fix(minute = 0).copy(fixTime = it, rxTime = it) }
        return AnimalRecord(Samples.subject("Nala"), recent = fixes, intervals = state).pace(global)
    }

    @Test
    fun `without a change it is what is observed`() {
        assertEquals(Pace(60.seconds, isKnown = true), paceOf(null, before = 60.seconds))
        // The app has asked for it, but it has not happened.
        val pending = search.copy(status = IntervalStatus.PENDING, confirmedAt = null)
        assertEquals(Pace(60.seconds, isKnown = true), paceOf(pending, before = 60.seconds))
    }

    @Test
    fun `a search counts from its confirmation, although some packets are lost`() {
        assertEquals(Pace(15.seconds, isKnown = true), paceOf(search, before = 60.seconds))
        val lossy = List(20) { 30.seconds * it }
        assertEquals(Pace(15.seconds, isKnown = true), paceOf(search, before = 60.seconds, after = lossy))
    }

    @Test
    fun `back to normal, it is not late because it was fast before`() {
        assertEquals(Pace(120.seconds, isKnown = true), paceOf(normal, before = 15.seconds))
        // With the intervals of the factory nobody knows it until it is seen.
        val factory = normal.copy(hasSmartBroadcast = true)
        assertEquals(Pace(60.seconds, isKnown = false), paceOf(factory, before = 15.seconds))
    }

    @Test
    fun `what is observed since it is normal counts more, because anyone can change it`() {
        val slower = List(20) { 5.minutes * it }
        assertEquals(Pace(5.minutes, isKnown = true), paceOf(normal, before = 15.seconds, after = slower))
    }
}
