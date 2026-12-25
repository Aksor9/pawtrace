package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy

/**
 * Leaves out the positions that say too little or that cannot be true (steps 2 and 3 of SDD §10.6). It needs
 * them in order.
 */
internal class FixFilter(
    private val maxSpeedKmh: Int,
    private val maxUncertaintyM: Int,
) {
    constructor(maxSpeedKmh: Int, settings: AppSettings) :
        this(maxSpeedKmh, settings[Defaults.STATS_MAX_UNCERTAINTY_M])

    private var last: TrackPoint? = null

    fun accepts(point: TrackPoint): Boolean {
        val isGood = point.uncertaintyM <= maxUncertaintyM && last?.let { isPossible(it, point) } != false
        if (isGood) last = point
        return isGood
    }

    private fun isPossible(
        from: TrackPoint,
        to: TrackPoint,
    ) = Geodesy.speedKmh(from.position, to.position, to.time - from.time) <= maxSpeedKmh
}
