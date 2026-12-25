package org.pawtrace.core.domain.mesh

/**
 * How often a collar sends its position and how often it reads its GPS. They always change together: if the
 * GPS is slower, the collar repeats the same position (SDD §9.8). 0 is the default of the firmware.
 */
public data class TrackerIntervals(
    public val positionSec: Int,
    public val gpsSec: Int,
) {
    init {
        require(positionSec >= 0 && gpsSec >= 0) { "Negative interval" }
    }
}
