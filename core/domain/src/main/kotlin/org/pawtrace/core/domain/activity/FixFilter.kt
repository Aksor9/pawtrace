package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.PositionFix

/**
 * Leaves out the positions of an animal that say too little or that cannot be true (steps 2 and 3 of SDD
 * §10.6). It needs them in order.
 */
internal class FixFilter(
    private val maxSpeedKmh: Int,
    private val settings: AppSettings,
) {
    private var last: PositionFix? = null

    fun accepts(fix: PositionFix): Boolean {
        val isGood = isAccurate(fix) && last?.let { isPossible(it, fix) } != false
        if (isGood) last = fix
        return isGood
    }

    /** What the tracker does not say is not held against it, or many would have no route at all. */
    private fun isAccurate(fix: PositionFix): Boolean {
        val radiusM =
            when (val uncertainty = PositionUncertainty.of(fix, settings)) {
                is PositionUncertainty.Known -> uncertainty.radiusM
                is PositionUncertainty.Unknown -> uncertainty.atLeastM
            }
        return radiusM <= settings[Defaults.STATS_MAX_UNCERTAINTY_M]
    }

    private fun isPossible(
        from: PositionFix,
        to: PositionFix,
    ) = Geodesy.speedKmh(from.position, to.position, to.fixTime - from.fixTime) <= maxSpeedKmh
}
