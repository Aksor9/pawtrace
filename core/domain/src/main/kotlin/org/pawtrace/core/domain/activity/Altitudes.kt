package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.ElevationSource

/**
 * The altitude of the GPS and that of the ground, each one on its own: they can be tens of metres apart, so going
 * from one to the other would look like a climb.
 */
internal class Altitudes(
    private val rules: ActivityRules,
) {
    private val gps = AltitudeMeter(rules.elevationSmoothing, rules.elevationHysteresisM)
    private val ground = AltitudeMeter(rules.elevationSmoothing, rules.elevationHysteresisM)

    /** The relief maps cover all the way. */
    private var isGroundKnown = true

    val climb: Climb?
        get() =
            when (rules.elevationSource) {
                ElevationSource.GPS -> gps.climb
                ElevationSource.ELEVATION_MODEL -> ground.climb
                ElevationSource.AUTOMATIC -> if (isGroundKnown) ground.climb else gps.climb ?: ground.climb
            }

    fun add(point: TrackPoint) {
        point.altitudeM?.let(gps::add)
        point.groundM?.let(ground::add)
        if (point.groundM == null) isGroundKnown = false
    }

    fun cut() {
        gps.cut()
        ground.cut()
    }
}
