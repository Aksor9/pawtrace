package org.pawtrace.core.domain.freshness

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** How much the last position of a subject can be trusted to be where it is now (SDD §11.2). */
public enum class Freshness {
    /** Nothing was ever received. */
    NO_DATA,
    LIVE,
    DELAYED,
    STALE,

    /** A critical alert is active or the user said so. It never depends on the age alone (REV-06). */
    LOST,
}

/** Ages that separate the states of one subject. They never decrease: [live] ≤ [stale] ≤ [lost]. */
public data class FreshnessThresholds(
    public val live: Duration,
    public val stale: Duration,
    /** Silence after which the alert engine raises a critical alert. */
    public val lost: Duration,
) {
    /** That of a position of this [age], for all that the age alone can tell. */
    public fun at(age: Duration): Freshness =
        when {
            age > stale -> Freshness.STALE
            age > live -> Freshness.DELAYED
            else -> Freshness.LIVE
        }

    public companion object {
        /** Multiples of the [effectiveInterval], with a minimum for fast trackers (REV-03). */
        public fun of(
            effectiveInterval: Duration,
            subject: EffectiveSubjectSettings,
            global: AppSettings,
        ): FreshnessThresholds {
            val live = effectiveInterval * global[Defaults.FRESH_LIVE_FACTOR]
            val stale =
                maxOf(
                    global[Defaults.FRESH_MIN_STALE_AFTER_SEC].seconds,
                    effectiveInterval * subject.staleAfterIntervals.value,
                    live,
                )
            val lost =
                maxOf(
                    global[Defaults.FRESH_MIN_LOST_AFTER_SEC].seconds,
                    effectiveInterval * subject.lostAfterIntervals.value,
                    stale,
                )
            return FreshnessThresholds(live, stale, lost)
        }
    }
}

/** Computes the state of a subject. Pure: the same input always gives the same result. */
public object FreshnessCalculator {
    /** Age of a position. A time slightly in the future, due to clocks that disagree, counts as zero. */
    public fun age(
        fix: PositionFix,
        now: Instant,
    ): Duration = (now - fix.fixTime).coerceAtLeast(Duration.ZERO)

    /**
     * @param lost whether the subject has an active critical alert or a manual mark. A warning, such
     *   as that of the virtual leash, is not enough.
     */
    public fun compute(
        latest: PositionFix?,
        thresholds: FreshnessThresholds,
        now: Instant,
        lost: Boolean = false,
    ): Freshness =
        when {
            lost -> Freshness.LOST
            latest == null -> Freshness.NO_DATA
            else -> byAge(latest, thresholds.at(age(latest, now)))
        }

    private fun byAge(
        fix: PositionFix,
        freshness: Freshness,
    ): Freshness =
        // The node database does not prove that the tracker was heard now (REV-04).
        if (freshness == Freshness.LIVE && fix.source == PositionSource.NODEDB) Freshness.DELAYED else freshness
}
