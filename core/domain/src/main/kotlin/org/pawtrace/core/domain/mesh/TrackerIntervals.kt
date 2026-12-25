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

    /** The defaults of the firmware are slow. */
    internal fun isAsFastAs(other: TrackerIntervals): Boolean =
        positionSec.isAsShortAs(other.positionSec) && gpsSec.isAsShortAs(other.gpsSec)

    private fun Int.isAsShortAs(other: Int) = other == 0 || this in 1..other
}
