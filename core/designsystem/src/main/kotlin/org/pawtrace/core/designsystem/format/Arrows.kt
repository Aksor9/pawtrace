package org.pawtrace.core.designsystem.format

import org.pawtrace.core.model.Heading

/** An arrow with a wrong compass sends the user to the wrong place, so then there is none. */
fun arrowDeg(
    bearingDeg: Double?,
    heading: Heading?,
): Float? =
    if (bearingDeg == null || heading == null || heading.needsCalibration) {
        null
    } else {
        screenDeg(bearingDeg, heading)
    }

/** From the top of the screen, clockwise, when the phone points at [heading]. */
fun screenDeg(
    bearingDeg: Double,
    heading: Heading,
): Float = (bearingDeg - heading.trueDegrees).mod(FULL_TURN).toFloat()

private const val FULL_TURN = 360.0
