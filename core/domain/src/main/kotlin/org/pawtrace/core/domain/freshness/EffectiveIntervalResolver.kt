package org.pawtrace.core.domain.freshness

import org.pawtrace.core.common.median
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.settings.ValueOrigin
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How often a tracker reports. */
public data class Pace(
    public val interval: Duration,
    /** False if it is only what is expected of any tracker, because nobody knows this one yet. */
    public val isKnown: Boolean,
)

/** Decides how often a tracker is expected to report, which is what makes a silence long or short (REV-03). */
public object EffectiveIntervalResolver {
    /**
     * In order of preference:
     *
     * 1. [confirmed], the interval of the profile that the tracker is known to use. A tracker that was
     *    never provisioned has none.
     * 2. The pace observed in [recentFixes], once there are enough of them.
     * 3. The expected interval in the settings of the subject.
     *
     * @param recentFixes positions of the current tracker of the subject, in any order.
     */
    public fun resolve(
        confirmed: Duration?,
        recentFixes: Collection<PositionFix>,
        subject: EffectiveSubjectSettings,
        global: AppSettings,
    ): Duration = paceOf(confirmed, recentFixes, subject, global).interval

    /** The same, and whether it is known. If the user wrote it for this animal, it is. */
    public fun paceOf(
        confirmed: Duration?,
        recentFixes: Collection<PositionFix>,
        subject: EffectiveSubjectSettings,
        global: AppSettings,
    ): Pace {
        val known = confirmed ?: observed(recentFixes, global)
        val expected = subject.expectedIntervalSec
        return if (known != null) {
            Pace(known, isKnown = true)
        } else {
            Pace(expected.value.seconds, isKnown = expected.origin == ValueOrigin.ANIMAL)
        }
    }

    /** The median, so that a few lost packets do not change it. The pace is that of the receptions. */
    internal fun observed(
        fixes: Collection<PositionFix>,
        global: AppSettings,
    ): Duration? {
        val window = global[Defaults.FRESH_OBSERVED_INTERVAL_FIXES]
        val times =
            fixes
                .filter { it.source != PositionSource.NODEDB }
                .map { it.rxTime }
                .sortedDescending()
                .take(window)
        if (times.size < window) return null
        return times.zipWithNext { newer, older -> newer - older }.median()?.takeIf(Duration::isPositive)
    }
}
