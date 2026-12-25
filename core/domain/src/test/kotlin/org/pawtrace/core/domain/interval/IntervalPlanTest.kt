package org.pawtrace.core.domain.interval

import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class IntervalPlanTest {
    private val now = Samples.START
    private val conditions =
        IntervalConditions(
            isConnected = true,
            hasPrivateChannel = true,
            isBusy = false,
            isRefused = false,
            lastHeardAt = null,
            retry = 60.seconds,
            maxRetries = 2,
        )
    private val pending =
        IntervalState(Samples.NODE, IntervalProfile.SEARCH, TrackerIntervals(15, 5), requestedAt = now)
    private val restoring = pending.copy(status = IntervalStatus.RESTORING, original = TrackerIntervals(60, 30))

    @Test
    fun `it reads before it changes anything`() {
        val first = pending.plan(conditions, now)
        assertEquals(CommandType.READ_INTERVALS, first.order)
        assertEquals(now to 1, first.state.attemptedAt to first.state.attempts)
        assertEquals(CommandType.CHANGE_INTERVALS, restoring.plan(conditions, now).order)
    }

    @Test
    fun `nothing is sent without a gateway, twice, or once it is done`() {
        assertNull(pending.plan(conditions.copy(isConnected = false), now).order)
        assertNull(pending.plan(conditions.copy(isBusy = true), now).order)
        assertNull(pending.copy(status = IntervalStatus.CONFIRMED).plan(conditions, now).order)
    }

    @Test
    fun `a fast profile needs a private channel and a collar that obeys, but going back does not`() {
        listOf(conditions.copy(hasPrivateChannel = false), conditions.copy(isRefused = true)).forEach {
            assertNull(pending.plan(it, now).order)
            assertEquals(CommandType.CHANGE_INTERVALS, restoring.plan(it, now).order)
        }
    }

    @Test
    fun `a collar out of range is asked again when it is heard`() {
        val tried = pending.plan(conditions, now).state
        val later = now + 10.minutes
        assertNull(tried.plan(conditions, later).order)
        assertNull(tried.plan(conditions.copy(lastHeardAt = now - 1.seconds), later).order)
        val heard = conditions.copy(lastHeardAt = now + 5.seconds)
        assertEquals(CommandType.READ_INTERVALS, tried.plan(heard, later).order)
        // But not at once: maybe it only is far away.
        val soon = tried.plan(heard, now + 10.seconds)
        assertNull(soon.order)
        assertEquals(now + 60.seconds, soon.lookAgainAt)
    }

    @Test
    fun `it insists until it goes back, and after the last retry it says so`() {
        var state = restoring
        var at = now
        repeat(3) {
            val plan = state.plan(conditions, at)
            assertEquals(CommandType.CHANGE_INTERVALS, plan.order)
            assertFalse(plan.state.isOutOfSync)
            at += 60.seconds
            state = plan.state
            assertEquals(at, state.plan(conditions, at - 1.seconds).lookAgainAt)
        }
        val failed = state.plan(conditions, at)
        assertNull(failed.order)
        assertEquals(IntervalStatus.DESYNCED, failed.state.status)
        assertEquals(at, failed.state.failedAt)
        // It does not go on by itself.
        assertEquals(failed.state, failed.state.plan(conditions, at + 60.minutes).state)
    }

    @Test
    fun `without a gateway it says that the collar did not go back once the retries would have ended`() {
        val away = conditions.copy(isConnected = false)
        val home = restoring.copy(profile = IntervalProfile.NORMAL)
        val waiting = home.plan(away, now + 179.seconds)
        assertEquals(home to now + 180.seconds, waiting.state to waiting.lookAgainAt)
        assertEquals(IntervalStatus.DESYNCED, home.plan(away, now + 180.seconds).state.status)
        // During an outing the user already knows that the gateway is not there.
        val out = restoring.copy(profile = IntervalProfile.OUTING)
        assertEquals(IntervalPlan(out), out.plan(away, now + 180.seconds))
    }

    @Test
    fun `out of sync, it tries once each time that it hears the collar, and it is still out of sync`() {
        val lost =
            restoring.copy(
                status = IntervalStatus.DESYNCED,
                attempts = 3,
                attemptedAt = now,
                failedAt =
                    now + 60.seconds,
            )
        val heard = conditions.copy(lastHeardAt = now + 5.minutes)
        val again = lost.plan(heard, now + 5.minutes)
        assertEquals(CommandType.CHANGE_INTERVALS, again.order)
        assertEquals(IntervalStatus.RESTORING, again.state.status)
        assertTrue(again.state.isOutOfSync)
        val failed = again.state.plan(heard, now + 6.minutes)
        assertNull(failed.order)
        assertEquals(IntervalStatus.DESYNCED, failed.state.status)
        assertEquals(now + 60.seconds, failed.state.failedAt)
        assertFalse(again.state.confirmed(now + 6.minutes).isOutOfSync)
    }

    @Test
    fun `it looks again when a search ends, and if the clock of the phone goes back`() {
        val until = now + 30.minutes
        val done = pending.copy(status = IntervalStatus.CONFIRMED, expiresAt = until)
        assertEquals(until, done.plan(conditions, now).lookAgainAt)
        val future = restoring.copy(attempts = 1, attemptedAt = now + 60.minutes)
        assertEquals(CommandType.CHANGE_INTERVALS, future.plan(conditions, now).order)
    }
}
