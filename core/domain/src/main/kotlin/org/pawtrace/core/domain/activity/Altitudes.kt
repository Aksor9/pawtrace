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
        get() = rules.elevationSource.choose(isGroundKnown, gps.climb, ground.climb)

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

/** Only one of them, for the whole way. */
internal fun <T : Any> ElevationSource.choose(
    isGroundKnown: Boolean,
    gps: T?,
    ground: T?,
): T? =
    when (this) {
        ElevationSource.GPS -> gps
        ElevationSource.ELEVATION_MODEL -> ground
        ElevationSource.AUTOMATIC -> if (isGroundKnown) ground else gps ?: ground
    }
