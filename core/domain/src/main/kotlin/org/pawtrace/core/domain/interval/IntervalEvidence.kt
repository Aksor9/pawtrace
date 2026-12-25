package org.pawtrace.core.domain.interval

import org.pawtrace.core.domain.mesh.TrackerIntervals
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The collar said how it works. The first time, it is what the app will have to give back. But if it is as fast
 * as [agreed], what its owner says about it, or more, another phone can have done it, and those are the good ones.
 * If the app can not change it, there is nothing else to do.
 */
internal fun IntervalState.reported(
    intervals: TrackerIntervals,
    isSmart: Boolean,
    now: Instant,
    agreed: TrackerIntervals? = null,
): IntervalState {
    val informed =
        if (original == null) {
            // Now that it is known, the change goes at once.
            val own = agreed?.takeIf { intervals.isAsFastAs(it) } ?: intervals
            copy(
                original = own,
                hasSmartBroadcast = isSmart,
                requested = requested.neverSlowerThan(own),
                attempts = 0,
                attemptedAt = null,
            )
        } else {
            this
        }
    val isDone = informed.requested == intervals || !informed.canReplace(intervals)
    return if (isDone) informed.confirmed(now) else informed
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
internal fun IntervalState.isProvedBy(observed: Duration?): Boolean =
    status == IntervalStatus.PENDING && isFasterWith(observed) == true

/**
 * Whether [observed], the pace since the collar was confirmed, says that it is not fast any more: another phone
 * can have given it back its own intervals. With many lost packets it looks the same, so it has to be asked.
 */
internal fun IntervalState.isDeniedBy(observed: Duration?): Boolean =
    status == IntervalStatus.CONFIRMED && profile != IntervalProfile.NORMAL && isFasterWith(observed) == false

/** Which of its two paces is nearer, or `null` if it can not be said. */
private fun IntervalState.isFasterWith(observed: Duration?): Boolean? {
    val own = original?.takeUnless { hasSmartBroadcast }?.positionSec
    if (own == null || observed == null || requested.positionSec >= own) return null
    val seen = observed.inWholeSeconds
    return seen - requested.positionSec < own - seen
}

/** The app wants it as before, and nobody knows if it is. */
internal fun IntervalState.doubted(now: Instant): IntervalState =
    copy(status = IntervalStatus.PENDING, requestedAt = now, attempts = 0, attemptedAt = null, confirmedAt = null)
