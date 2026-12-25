package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.model.PositionFix
import kotlin.time.Duration

/** The way of an animal, always with what tells how good its [distanceM] is. */
public data class Route(
    /** At least this one, because nobody goes in a straight line from one position to the next one. */
    public val distanceM: Double = 0.0,
    /** How many positions are good. */
    public val fixes: Int = 0,
    /** The usual time from one position to the next one. `null` with fewer than two. */
    public val interval: Duration? = null,
    /** The time without gaps. */
    public val followed: Duration = Duration.ZERO,
) {
    public companion object {
        public fun of(
            fixes: Collection<PositionFix>,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): Route {
            val rules = ActivityRules.ofAnimal(own, global)
            val good = ActivityStats.goodOf(fixes.map { it.toTrackPoint(global) }, rules)
            val interval = StepTimes.of(good).median
            val walk = Walk(rules, rules.longestStep(interval))
            good.forEach(walk::add)
            return Route(walk.distanceM, walk.fixes, interval, walk.followed)
        }

        /** The good positions, cut where nobody knows the way. Each part has one or more. */
        public fun parts(
            fixes: Collection<PositionFix>,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): List<List<PositionFix>> {
            val rules = ActivityRules.ofAnimal(own, global)
            val filter = rules.filter()
            val good = fixes.sortedBy { it.fixTime }.filter { filter.accepts(it.toTrackPoint(global)) }
            val longest = rules.longestStep(StepTimes.of(good.map { it.toTrackPoint(global) }).median)
            val parts = mutableListOf<MutableList<PositionFix>>()
            good.forEach { fix ->
                val part = parts.lastOrNull()?.takeIf { fix.fixTime - it.last().fixTime <= longest }
                if (part == null) parts += mutableListOf(fix) else part += fix
            }
            return parts
        }
    }
}
