package org.pawtrace.core.domain.tracking

import org.pawtrace.core.domain.freshness.Freshness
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
