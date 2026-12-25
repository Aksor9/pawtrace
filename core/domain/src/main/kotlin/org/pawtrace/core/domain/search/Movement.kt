package org.pawtrace.core.domain.search

import org.pawtrace.core.domain.activity.FixFilter
import org.pawtrace.core.domain.activity.toTrackPoint
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource

/** Where the last positions of an animal were going (RF-GUI-02). Later it can have changed its mind. */
public sealed interface Movement {
    /** It moved less than what the GPS can be wrong. */
    public data object Still : Movement

    public data class Towards(
        /** Clockwise from the true north, in `[0, 360)`. */
        public val directionDeg: Double,
        /** In a straight line, so an animal that comes and goes is faster than this. */
        public val speedKmh: Double,
    ) : Movement
}

/**
 * From the first to the last of its positions that were recent when the last one was measured, or `null` if they
 * are fewer than `search.movementMinFixes`.
 *
 * @param fixes in any order, all of the same animal.
 */
internal fun movementOf(
    fixes: List<PositionFix>,
    thresholds: FreshnessThresholds,
    maxSpeedKmh: Int,
    settings: AppSettings,
): Movement? {
    val filter = FixFilter(maxSpeedKmh, settings)
    val end = fixes.maxOfOrNull { it.fixTime } ?: return null
    val recent =
        fixes
            .filter { it.source != PositionSource.NODEDB && end - it.fixTime <= thresholds.stale }
            .sortedBy { it.fixTime }
            .filter { filter.accepts(it.toTrackPoint(settings)) }
    return if (recent.size < settings[Defaults.SEARCH_MOVEMENT_MIN_FIXES]) {
        null
    } else {
        between(recent.first(), recent.last(), settings)
    }
}

private fun between(
    from: PositionFix,
    to: PositionFix,
    settings: AppSettings,
): Movement {
    val directionDeg = Geodesy.initialBearingDeg(from.position, to.position)
    val errorM =
        PositionUncertainty.of(from, settings).assumedM(settings) +
            PositionUncertainty.of(to, settings).assumedM(settings)
    return if (directionDeg == null || Geodesy.distanceM(from.position, to.position) <= errorM) {
        Movement.Still
    } else {
        Movement.Towards(directionDeg, Geodesy.speedKmh(from.position, to.position, to.fixTime - from.fixTime))
    }
}
