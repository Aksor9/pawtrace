package org.pawtrace.core.domain.interval

import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Instant

/** Goes towards [goal]. `null` if there is nothing to do with that collar, and nothing to remember. */
internal fun IntervalState?.towards(
    goal: IntervalGoal,
    node: NodeNum,
    now: Instant,
): IntervalState? =
    when {
        this?.profile == goal.profile -> {
            if (expiresAt == goal.expiresAt) this else renewed(goal, now)
        }

        goal.intervals == null -> {
            this?.original?.let { restoring(IntervalProfile.NORMAL, it, now) }
        }

        this?.original != null && goal.profile < profile && written.isNotEmpty() -> {
            restoring(goal.profile, goal.intervals.neverSlowerThan(original), now)
        }

        else -> {
            pending(goal, goal.intervals, node, now)
        }
    }

/** The user asks for the same again. If it has not happened yet, someone wants it now. */
private fun IntervalState.renewed(
    goal: IntervalGoal,
    now: Instant,
) = if (status == IntervalStatus.PENDING) {
    copy(expiresAt = goal.expiresAt, requestedAt = now, attempts = 0, attemptedAt = null)
} else {
    copy(expiresAt = goal.expiresAt)
}

private fun IntervalState.restoring(
    profile: IntervalProfile,
    intervals: TrackerIntervals,
    now: Instant,
): IntervalState {
    val state =
        IntervalState(
            node = node,
            profile = profile,
            requested = intervals,
            requestedAt = now,
            status = IntervalStatus.RESTORING,
            original = original,
            written = written,
            hasSmartBroadcast = hasSmartBroadcast,
        )
    // It never got to change it.
    return if (written.isEmpty()) state.confirmed(now) else state
}

/** What the collar had before is read again, unless the app is still changing it. */
private fun IntervalState?.pending(
    goal: IntervalGoal,
    intervals: TrackerIntervals,
    node: NodeNum,
    now: Instant,
): IntervalState {
    val changed = this?.takeUnless { it.profile == IntervalProfile.NORMAL && it.status == IntervalStatus.CONFIRMED }
    return IntervalState(
        node = node,
        profile = goal.profile,
        requested = changed?.original?.let(intervals::neverSlowerThan) ?: intervals,
        requestedAt = now,
        original = changed?.original,
        written = changed?.written.orEmpty(),
        hasSmartBroadcast = changed?.hasSmartBroadcast == true,
        expiresAt = goal.expiresAt,
    )
}

/** A collar that was already fast is not made slower by a profile that is there to hear it more. */
internal fun TrackerIntervals.neverSlowerThan(own: TrackerIntervals) =
    TrackerIntervals(fastest(positionSec, own.positionSec), fastest(gpsSec, own.gpsSec))

/** 0 is the default of the firmware, which is slow. */
private fun fastest(
    requestedSec: Int,
    ownSec: Int,
): Int = if (ownSec > 0) minOf(requestedSec, ownSec) else requestedSec
