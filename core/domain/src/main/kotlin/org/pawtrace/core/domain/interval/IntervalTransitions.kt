package org.pawtrace.core.domain.interval

import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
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

        this?.original != null && goal.profile < profile -> {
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
) = IntervalState(
    node = node,
    profile = profile,
    requested = intervals,
    requestedAt = now,
    status = IntervalStatus.RESTORING,
    original = original,
    hasSmartBroadcast = hasSmartBroadcast,
)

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
        hasSmartBroadcast = changed?.hasSmartBroadcast == true,
        expiresAt = goal.expiresAt,
    )
}

/** A collar that was already fast is not made slower by a profile that is there to hear it more. */
private fun TrackerIntervals.neverSlowerThan(own: TrackerIntervals) =
    TrackerIntervals(fastest(positionSec, own.positionSec), fastest(gpsSec, own.gpsSec))

/** 0 is the default of the firmware, which is slow. */
private fun fastest(
    requestedSec: Int,
    ownSec: Int,
): Int = if (ownSec > 0) minOf(requestedSec, ownSec) else requestedSec

/** The collar said how it works. The first time, it is what the app will have to give back. */
internal fun IntervalState.reported(
    intervals: TrackerIntervals,
    isSmart: Boolean,
    now: Instant,
): IntervalState {
    val informed =
        if (original == null) {
            // Now that it is known, the change goes at once.
            copy(
                original = intervals,
                hasSmartBroadcast = isSmart,
                requested = requested.neverSlowerThan(intervals),
                attempts = 0,
                attemptedAt = null,
            )
        } else {
            this
        }
    return if (informed.requested == intervals) informed.confirmed(now) else informed
}

internal fun IntervalState.confirmed(now: Instant): IntervalState =
    if (status == IntervalStatus.CONFIRMED) {
        this
    } else {
        copy(status = IntervalStatus.CONFIRMED, confirmedAt = now, failedAt = null, attempts = 0)
    }

/**
 * Whether [observed], the pace since the last attempt, says that the collar has changed although its answer
 * was lost. Only a faster one says something: with lost packets, any collar looks slower than it is.
 */
internal fun IntervalState.isProvedBy(observed: Duration?): Boolean {
    val own = original?.takeUnless { hasSmartBroadcast }?.positionSec
    if (status != IntervalStatus.PENDING || own == null || observed == null) return false
    val seen = observed.inWholeSeconds
    return requested.positionSec < own && seen - requested.positionSec < own - seen
}
