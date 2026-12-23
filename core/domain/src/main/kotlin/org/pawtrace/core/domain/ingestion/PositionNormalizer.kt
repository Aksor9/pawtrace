package org.pawtrace.core.domain.ingestion

import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import kotlin.time.Duration
import kotlin.time.Instant

/** Validation and times of a position that arrives (SDD §9.4). */
internal object PositionNormalizer {
    private val EPOCH = Instant.fromEpochSeconds(0)

    /**
     * The position with a time that can be trusted, or `null` if it is useless.
     *
     * @param tolerance largest difference between the clock of the node and that of the phone.
     */
    fun normalize(
        fix: PositionFix,
        tolerance: Duration,
    ): PositionFix? =
        when {
            fix.position.isZero -> {
                null
            }

            fix.source == PositionSource.NODEDB -> {
                fix.takeIf { isPast(it) }
            }

            fix.timeApproximate -> {
                fix
            }

            (fix.fixTime - fix.rxTime).absoluteValue > tolerance -> {
                fix.copy(fixTime = fix.rxTime, timeApproximate = true)
            }

            // A clock slightly ahead must not make the position look newer than the next ones.
            else -> {
                fix.copy(fixTime = minOf(fix.fixTime, fix.rxTime))
            }
        }

    /**
     * An old position has no other time than its own: that of the reception would make it look new
     * (REV-04). So without a time, or with one in the future, nothing can be done with it.
     */
    private fun isPast(fix: PositionFix) = fix.fixTime > EPOCH && fix.fixTime <= fix.rxTime
}
