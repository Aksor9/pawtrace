package org.pawtrace.core.domain.interval

import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.TrackerIntervals
import kotlin.time.Duration
import kotlin.time.Instant

/** What the app wants from a collar now. */
internal data class IntervalGoal(
    val profile: IntervalProfile,
    /** What it is. A normal collar uses its own ones. */
    val intervals: TrackerIntervals? = null,
    val expiresAt: Instant? = null,
)

/** What decides if the app can try again now. */
internal data class IntervalConditions(
    /** The gateway is there. */
    val isConnected: Boolean,
    /** A collar whose positions go in a public channel does not keep a fast profile (SDD §9.8). */
    val hasPrivateChannel: Boolean,
    /** There is an order for the collar that has not ended. */
    val isBusy: Boolean,
    /** It said that it does not accept orders from this gateway, so asking again is useless. */
    val isRefused: Boolean,
    val lastHeardAt: Instant?,
    val retry: Duration,
    val maxRetries: Int,
)

/** What to do now with a collar. */
internal data class IntervalPlan(
    val state: IntervalState,
    /** What to send. */
    val order: CommandType? = null,
    /** When something can change without anything new. */
    val lookAgainAt: Instant? = null,
)

internal fun IntervalState.plan(
    conditions: IntervalConditions,
    now: Instant,
): IntervalPlan {
    // Without the gateway nobody can try. The app does not wait for it for ever before it says so.
    val patienceEndsAt = (requestedAt + conditions.retry * (conditions.maxRetries + 1)).takeIf { isGoingBackAlone }
    // If the clock of the phone went back, the last attempt says nothing.
    val retryAt = attemptedAt?.takeIf { it <= now }?.plus(conditions.retry) ?: now
    val turn = conditions.turnOf(this)
    val plan =
        when {
            status == IntervalStatus.CONFIRMED -> IntervalPlan(this)
            !conditions.isConnected && patienceEndsAt != null -> waitUntil(patienceEndsAt, now)
            turn == Turn.LATER -> IntervalPlan(this)
            now < retryAt -> IntervalPlan(this, lookAgainAt = retryAt)
            turn == Turn.NEVER -> IntervalPlan(desynced(now))
            else -> attempt(now)
        }
    return plan.copy(lookAgainAt = listOfNotNull(plan.lookAgainAt, expiresAt).minOrNull())
}

/** To its own intervals, with no outing that needs the gateway for something else. */
private val IntervalState.isGoingBackAlone: Boolean
    get() = profile == IntervalProfile.NORMAL && status == IntervalStatus.RESTORING

private fun IntervalState.waitUntil(
    end: Instant,
    now: Instant,
) = if (now < end) IntervalPlan(this, lookAgainAt = end) else IntervalPlan(desynced(now))

private enum class Turn {
    NOW,

    /** When something else happens. */
    LATER,

    /** There were enough retries. */
    NEVER,
}

private fun IntervalConditions.turnOf(state: IntervalState): Turn {
    val isFirst = state.attemptedAt == null
    // Any packet of the collar says that it is within reach again.
    val isHeard = isFirst || (lastHeardAt != null && lastHeardAt > state.attemptedAt)
    return when {
        !isConnected || isBusy -> Turn.LATER
        state.status == IntervalStatus.PENDING -> if (isHeard && isUseful) Turn.NOW else Turn.LATER
        state.status == IntervalStatus.DESYNCED -> if (isHeard) Turn.NOW else Turn.LATER
        state.attempts > maxRetries -> Turn.NEVER
        else -> Turn.NOW
    }
}

private val IntervalConditions.isUseful: Boolean get() = hasPrivateChannel && !isRefused

private fun IntervalState.desynced(now: Instant) = copy(status = IntervalStatus.DESYNCED, failedAt = failedAt ?: now)

private fun IntervalState.attempt(now: Instant): IntervalPlan {
    val next = if (status == IntervalStatus.DESYNCED) IntervalStatus.RESTORING else status
    val order = if (original == null) CommandType.READ_INTERVALS else CommandType.CHANGE_INTERVALS
    // The order can arrive although its answer does not.
    val sent = if (order == CommandType.CHANGE_INTERVALS) written + requested else written
    return IntervalPlan(copy(status = next, written = sent, attempts = attempts + 1, attemptedAt = now), order)
}
