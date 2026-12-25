package org.pawtrace.core.domain.interval

import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.model.NodeNum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** How often a collar works, from the slowest one to the fastest one (SDD §9.8). */
public enum class IntervalProfile {
    /** Its own intervals, whichever they are. */
    NORMAL,
    OUTING,
    SEARCH,
}

public enum class IntervalStatus {
    /** The app wants a faster collar, and nobody knows if it is. */
    PENDING,
    CONFIRMED,

    /** The app wants a slower collar, and it can still be fast. */
    RESTORING,

    /** It did not go back after all the retries, so maybe it is spending its battery. */
    DESYNCED,
}

/**
 * What the app wants from a collar and what it knows about it (SDD §9.8). A collar that the app never
 * changed has none.
 */
public data class IntervalState(
    public val node: NodeNum,
    /** The one that the app wants. */
    public val profile: IntervalProfile,
    /** What [profile] is for this collar. */
    public val requested: TrackerIntervals,
    public val requestedAt: Instant,
    public val status: IntervalStatus = IntervalStatus.PENDING,
    /** The intervals that it really had, to give them back. Until they are known nothing is changed. */
    public val original: TrackerIntervals? = null,
    /** What this app has written in the collar since it is not normal. The rest is from other phones. */
    public val written: Set<TrackerIntervals> = emptySet(),
    /** With its own intervals, it can speak earlier when it moves. */
    public val hasSmartBroadcast: Boolean = false,
    /** How many times the app has tried to get what it wants. */
    public val attempts: Int = 0,
    public val attemptedAt: Instant? = null,
    public val confirmedAt: Instant? = null,
    /** Since then it is out of sync, also while the app tries again. */
    public val failedAt: Instant? = null,
    /** A search ends then, although nobody turns it off. */
    public val expiresAt: Instant? = null,
) {
    /**
     * Whether the app can change a collar that works with [current]. It only takes away what it has written, and
     * it does not make slower what another phone has made faster (REV-11).
     */
    public fun canReplace(current: TrackerIntervals): Boolean =
        current in written || (profile != IntervalProfile.NORMAL && !current.isAsFastAs(requested))

    /** The collar can be faster than its owner believes, and the app could not solve it. */
    public val isOutOfSync: Boolean get() = failedAt != null

    /** It works again with its own intervals, and the collar has said so. */
    public val isRestored: Boolean
        get() = profile == IntervalProfile.NORMAL && status == IntervalStatus.CONFIRMED && !isOutOfSync

    /** The app has something to do with the collar soon, so it can not leave the gateway. */
    public val needsGateway: Boolean
        get() = !isOutOfSync && (profile != IntervalProfile.NORMAL || status != IntervalStatus.CONFIRMED)

    /** How long the search goes on, or `null` if there is none. */
    public fun searchLeft(now: Instant): Duration? =
        expiresAt?.minus(now)?.takeIf { profile == IntervalProfile.SEARCH && it.isPositive() }

    /** How often it is known to speak, or `null` if nobody can say it. */
    public val confirmedPace: Duration?
        get() {
            val isPace = profile != IntervalProfile.NORMAL || !hasSmartBroadcast
            // With 0 it depends on its firmware and on its role.
            val known = requested.positionSec.takeIf { it > 0 && isPace && status == IntervalStatus.CONFIRMED }
            return known?.seconds
        }
}
