package org.pawtrace.core.domain.position

import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.PrivacyTruncation
import org.pawtrace.core.model.PositionFix

/** How far from the received position the tracker may have been (RF-MAP-05). */
public sealed interface PositionUncertainty {
    /** Whether the position is good enough to decide something with it. One that says nothing about it is. */
    public fun isAcceptable(global: AppSettings): Boolean {
        val radiusM =
            when (this) {
                is Known -> radiusM
                is Unknown -> atLeastM
            }
        return radiusM <= global[Defaults.ALERT_MAX_UNCERTAINTY_M]
    }

    /** To compare with a distance. What the tracker does not say is taken for that of a perfect fix. */
    public fun assumedM(global: AppSettings): Double =
        when (this) {
            is Known -> radiusM
            is Unknown -> maxOf(atLeastM, global[Defaults.POS_UERE_M].toDouble())
        }

    public data class Known(
        public val radiusM: Double,
    ) : PositionUncertainty

    /**
     * The tracker did not say how good its GPS fix was, and the app does not invent it. If the channel
     * truncates positions, the error can reach at least [atLeastM] metres.
     */
    public data class Unknown(
        public val atLeastM: Double = 0.0,
    ) : PositionUncertainty

    public companion object {
        /**
         * The error of the GPS, as DOP × `pos.uereM`, plus that of the privacy truncation. The bits of
         * precision only tell the second one (REV-01).
         */
        public fun of(
            fix: PositionFix,
            global: AppSettings,
        ): PositionUncertainty {
            val truncationM = fix.precisionBits?.let { PrivacyTruncation.radiusM(fix.position, it) } ?: 0.0
            return when (val dop = fix.pdop) {
                null -> Unknown(truncationM)
                else -> Known(dop * global[Defaults.POS_UERE_M] + truncationM)
            }
        }
    }
}
