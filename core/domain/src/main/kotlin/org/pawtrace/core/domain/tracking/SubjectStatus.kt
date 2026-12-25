package org.pawtrace.core.domain.tracking

import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject
import kotlin.time.Duration

/** What the app knows now about an animal. */
public data class SubjectStatus(
    public val subject: Subject,
    public val freshness: Freshness,
    /** The most recent one, or `null` if nothing was ever received. */
    public val position: LastPosition? = null,
    public val battery: Battery? = null,
    /** Its positions wait until the user says that its tracker, whose key has changed, is the same one. */
    public val isTrackerSuspect: Boolean = false,
    /** If the app has ever changed how often its tracker works. */
    public val intervals: IntervalState? = null,
    /** How long its search goes on, or `null` if there is none. */
    public val searchLeft: Duration? = null,
    /** `null` if it wears none. */
    public val tracker: TrackerStatus? = null,
) {
    public companion object {
        /** First the one that needs more attention, which among equals is the one with the oldest position. */
        public val WORST_FIRST: Comparator<SubjectStatus> =
            compareBy<SubjectStatus> { ATTENTION.indexOf(it.freshness) }
                .thenByDescending { it.position?.age ?: Duration.ZERO }

        /** Without data comes before the delayed ones: maybe its tracker is off since the start. */
        private val ATTENTION =
            listOf(Freshness.LOST, Freshness.STALE, Freshness.NO_DATA, Freshness.DELAYED, Freshness.LIVE)
    }
}

/** Whether the tracker of an animal knows where it is. */
public data class TrackerStatus(
    /** The most recent position with an acceptable accuracy, although it comes from another animal. */
    public val validFix: LastPosition? = null,
    /** What the age of [validFix] means. */
    public val freshness: Freshness = Freshness.NO_DATA,
    /** It is on and within reach, because it has said something lately, a position or not. */
    public val isHeard: Boolean = false,
)

/** A position always goes with its age (P3). */
public data class LastPosition(
    public val fix: PositionFix,
    public val age: Duration,
    public val uncertainty: PositionUncertainty,
)

public data class Battery(
    public val percent: Int,
    public val isLow: Boolean,
)
