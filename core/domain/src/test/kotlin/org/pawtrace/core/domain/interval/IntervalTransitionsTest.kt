package org.pawtrace.core.domain.interval

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class IntervalTransitionsTest {
    private val now = Samples.START
    private val own = TrackerIntervals(60, 30)
    private val fast = TrackerIntervals(15, 5)
    private val steady = TrackerIntervals(30, 15)
    private val until = now + 30.minutes
    private val normal = IntervalGoal(IntervalProfile.NORMAL)
    private val outing = IntervalGoal(IntervalProfile.OUTING, steady)
    private val search = IntervalGoal(IntervalProfile.SEARCH, fast, until)

    private val untouched: IntervalState? = null

    private fun IntervalState?.towards(goal: IntervalGoal) = towards(goal, Samples.NODE, now)

    private fun started(goal: IntervalGoal) = checkNotNull(untouched.towards(goal))

    /** The app asked for it, and the collar did it. */
    private fun confirmed(goal: IntervalGoal) = started(goal).reported(own, isSmart = false, now).changed()

    private fun IntervalState.changed() = copy(written = written + requested).reported(requested, isSmart = false, now)

    private fun IntervalState?.summary() = this?.let { Triple(it.profile, it.status, it.requested) }

    @Test
    fun `a collar that nobody changed has nothing to give back`() {
        assertNull(untouched.towards(normal))
        // It was asked for something, but the app does not even know how it was.
        assertNull(started(search).towards(normal))
    }

    @Test
    fun `it goes from normal to an outing and back`() {
        val asked = started(outing)
        assertEquals(IntervalStatus.PENDING, asked.status)
        assertNull(asked.original)
        val known = asked.reported(own, isSmart = false, now)
        assertEquals(own, known.original)
        assertEquals(IntervalStatus.PENDING, known.status)
        val changed = known.changed()
        assertEquals(IntervalStatus.CONFIRMED, changed.status)
        assertEquals(30.seconds, changed.confirmedPace)
        val restoring = changed.towards(normal)
        assertEquals(Triple(IntervalProfile.NORMAL, IntervalStatus.RESTORING, own), restoring.summary())
        assertNull(restoring?.confirmedPace)
        val restored = restoring?.reported(own, isSmart = false, now)
        assertEquals(Triple(IntervalProfile.NORMAL, IntervalStatus.CONFIRMED, own), restored.summary())
        assertEquals(60.seconds, restored?.confirmedPace)
    }

    @Test
    fun `a search in an outing goes back to the outing, and never forgets how the collar was`() {
        val searching = confirmed(outing).towards(search)
        assertEquals(Triple(IntervalProfile.SEARCH, IntervalStatus.PENDING, fast), searching.summary())
        assertEquals(own, searching?.original)
        assertEquals(until, searching?.expiresAt)
        val back = searching.towards(outing)
        assertEquals(Triple(IntervalProfile.OUTING, IntervalStatus.RESTORING, steady), back.summary())
        assertNull(back?.expiresAt)
        assertEquals(own, back.towards(normal)?.requested)
    }

    @Test
    fun `a collar that is still going back can be needed again`() {
        val again = confirmed(search).towards(normal).towards(search)
        assertEquals(IntervalStatus.PENDING, again?.status)
        // What it says now can be the fast interval, so it is not its own one.
        assertEquals(own, again?.original)
        val later = confirmed(search).towards(normal)?.reported(own, isSmart = false, now)
        // Since then the user can have changed it with another app.
        assertNull(later.towards(search)?.original)
    }

    @Test
    fun `asking again for a search extends it, and tries at once if it was still waiting`() {
        val longer = search.copy(expiresAt = until + 5.minutes)
        val waiting = started(search).copy(attempts = 2, attemptedAt = now)
        assertNull(waiting.towards(longer)?.attemptedAt)
        assertEquals(until + 5.minutes, waiting.towards(longer)?.expiresAt)
        val done = confirmed(search).copy(attemptedAt = now)
        assertEquals(done.copy(expiresAt = longer.expiresAt), done.towards(longer))
        assertSame(done, done.towards(search))
    }

    @Test
    fun `a collar that was already faster is not made slower`() {
        val quick = TrackerIntervals(10, 20)
        val state = started(search).reported(quick, isSmart = false, now)
        assertEquals(TrackerIntervals(10, 5), state.requested)
        val same = started(search).reported(TrackerIntervals(10, 5), isSmart = false, now)
        assertEquals(IntervalStatus.CONFIRMED, same.status)
        // 0 is the default of the firmware, which is slow.
        assertEquals(fast, started(search).reported(TrackerIntervals(0, 0), isSmart = false, now).requested)
    }

    @Test
    fun `with the intervals of the factory nobody knows how often it speaks`() {
        val factory = confirmed(search).copy(original = TrackerIntervals(900, 120), hasSmartBroadcast = true)
        assertEquals(15.seconds, factory.confirmedPace)
        val restored = factory.towards(normal)?.reported(TrackerIntervals(900, 120), isSmart = true, now)
        assertEquals(IntervalStatus.CONFIRMED, restored?.status)
        assertNull(restored?.confirmedPace)
    }

    @Test
    fun `what the collar says about something old changes nothing`() {
        val restoring = checkNotNull(confirmed(search).towards(normal))
        assertSame(restoring, restoring.reported(fast, isSmart = false, now))
        val done = confirmed(search)
        assertSame(done, done.confirmed(now + 1.minutes))
    }

    @Test
    fun `only a faster pace proves that the collar changed`() {
        val pending = started(search).reported(own, isSmart = false, now)
        assertTrue(pending.isProvedBy(16.seconds))
        assertFalse(pending.isProvedBy(50.seconds))
        assertFalse(pending.isProvedBy(null))
        // Its own pace depends on how much it moves.
        assertFalse(pending.copy(hasSmartBroadcast = true).isProvedBy(16.seconds))
        assertFalse(started(search).isProvedBy(16.seconds))
        // It can be that its packets are lost.
        assertFalse(checkNotNull(confirmed(search).towards(normal)).isProvedBy(2.minutes))
    }

    @Test
    fun `a collar that another phone has made faster gives back what whoever set it up said`() {
        val searching = started(search)
        val fastAlready = searching.reported(steady, isSmart = false, now, agreed = own)
        assertEquals(own to IntervalStatus.PENDING, fastAlready.original to fastAlready.status)
        assertEquals(own, fastAlready.changed().towards(normal)?.requested)
        // Its owner has made it slower since then.
        val slower = TrackerIntervals(300, 120)
        assertEquals(slower, searching.reported(slower, isSmart = false, now, agreed = own).original)
    }

    @Test
    fun `the app takes away only what it has written`() {
        val restoring = checkNotNull(confirmed(search).towards(normal))
        assertTrue(restoring.canReplace(fast))
        assertFalse(restoring.canReplace(steady))
        assertEquals(IntervalStatus.CONFIRMED, restoring.reported(steady, isSmart = false, now).status)
        // Another phone had made it fast enough, so there was nothing to change.
        val lucky = started(outing).reported(fast, isSmart = false, now, agreed = own)
        assertEquals(IntervalStatus.CONFIRMED, lucky.status)
        assertEquals(Triple(IntervalProfile.NORMAL, IntervalStatus.CONFIRMED, own), lucky.towards(normal).summary())
        // What the app wrote for the search is still there, and an outing does not need so much.
        assertTrue(checkNotNull(restoring.towards(outing)).canReplace(fast))
    }

    @Test
    fun `a collar that looks slow again has to be asked`() {
        val fastOne = confirmed(search)
        assertTrue(fastOne.isDeniedBy(60.seconds))
        assertFalse(fastOne.isDeniedBy(20.seconds))
        assertFalse(fastOne.isDeniedBy(null))
        assertFalse(started(search).isDeniedBy(60.seconds))
        assertFalse(checkNotNull(fastOne.towards(normal)?.confirmed(now)).isDeniedBy(60.seconds))
        val asked = fastOne.copy(attempts = 3, attemptedAt = now).doubted(now + 1.minutes)
        assertEquals(Triple(IntervalProfile.SEARCH, IntervalStatus.PENDING, fast), asked.summary())
        assertEquals(
            listOf<Any?>(until, 0, null, null),
            asked.run { listOf(expiresAt, attempts, attemptedAt, confirmedAt) },
        )
    }

    @Test
    fun `the intervals make sense`() {
        assertNotNull(runCatching { TrackerIntervals(-1, 0) }.exceptionOrNull())
        assertNull(confirmed(search).copy(requested = TrackerIntervals(0, 0)).confirmedPace)
    }
}
