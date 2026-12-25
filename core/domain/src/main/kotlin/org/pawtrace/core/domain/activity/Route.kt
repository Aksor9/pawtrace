package org.pawtrace.core.domain.activity

import org.pawtrace.core.common.median
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.PositionFix
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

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
        /** Steps 1 to 6 of SDD §10.6. S12-T01 adds the rest. */
        public fun of(
            fixes: Collection<PositionFix>,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): Route {
            val good = good(fixes, own, global)
            val legs = legs(good)
            val interval = legs.map { it.duration }.median()
            val longest = longest(interval, good.size, own, global)
            return Route(
                distanceM = legs.distanceM(longest, global[Defaults.STATS_STATIONARY_JITTER_M]),
                fixes = good.size,
                interval = interval,
                followed = legs.map { it.duration }.filter { it <= longest }.fold(Duration.ZERO, Duration::plus),
            )
        }

        /** The same good positions, cut where nobody knows the way. Each part has one or more. */
        public fun parts(
            fixes: Collection<PositionFix>,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): List<List<PositionFix>> {
            val good = good(fixes, own, global)
            val longest = longest(legs(good).map { it.duration }.median(), good.size, own, global)
            val parts = mutableListOf<MutableList<PositionFix>>()
            good.forEach { fix ->
                val last = parts.lastOrNull()
                if (last == null ||
                    fix.fixTime - last.last().fixTime > longest
                ) {
                    parts += mutableListOf(fix)
                } else {
                    last += fix
                }
            }
            return parts
        }

        private fun good(
            fixes: Collection<PositionFix>,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): List<PositionFix> {
            val filter = FixFilter(own.maxSpeedKmh.value, global)
            return fixes.sortedBy { it.fixTime }.filter(filter::accepts)
        }

        private fun legs(good: List<PositionFix>) =
            good.zipWithNext { from, to -> Leg(from.position, to.position, to.fixTime - from.fixTime) }

        /** Between two positions of the same part. */
        private fun longest(
            interval: Duration?,
            fixes: Int,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ) = expected(interval, fixes, own, global) * global[Defaults.STATS_GAP_FACTOR]

        /** With few positions, their pace says little, and a slow tracker is not full of gaps. */
        private fun expected(
            interval: Duration?,
            fixes: Int,
            own: EffectiveSubjectSettings,
            global: AppSettings,
        ): Duration {
            val usual = own.expectedIntervalSec.value.seconds
            val areEnough = fixes >= global[Defaults.FRESH_OBSERVED_INTERVAL_FIXES]
            return if (interval == null) {
                usual
            } else if (areEnough) {
                interval
            } else {
                maxOf(interval, usual)
            }
        }

        /**
         * Nobody knows the way in a gap longer than [longest]. A step shorter than [jitterM] can be an error of
         * the GPS, so the next one is measured from the same place: an animal that walks slowly also gets far.
         */
        private fun List<Leg>.distanceM(
            longest: Duration,
            jitterM: Int,
        ): Double {
            var total = 0.0
            var start = firstOrNull()?.from
            forEach { leg ->
                val stepM = start?.let { Geodesy.distanceM(it, leg.to) } ?: 0.0
                val isGap = leg.duration > longest
                if (!isGap && stepM >= jitterM) total += stepM
                if (isGap || stepM >= jitterM) start = leg.to
            }
            return total
        }
    }

    private class Leg(
        val from: LatLonE7,
        val to: LatLonE7,
        val duration: Duration,
    )
}
