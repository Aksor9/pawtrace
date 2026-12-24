package org.pawtrace.core.domain.alert

import org.pawtrace.core.common.percentOf
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.geo.medianOf
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.PositionFix
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Reads the rule about an animal that does not move: it can have lost its collar, or need help (NF-02).
 *
 * @param heard its positions, newest first. They reach as far back as [reach] says.
 * @param longestGap between two positions. After a longer one, nobody knows what the animal did meanwhile.
 */
internal class StillnessReader(
    private val heard: List<PositionFix>,
    private val longestGap: Duration,
    private val input: AlertInput,
) {
    private val settings = input.settings
    private val confirmations = settings[Defaults.ALERT_CONFIRM_FIXES]

    fun read(rule: AlertRule.Immobile): Reading {
        val stay = stayOf(rule.reach(settings))
        if (stay.isEmpty()) return Reading.Unknown
        val centre = medianOf(stay.map { it.position })
        val radiusM = rule.radiusM ?: settings[Defaults.ALERT_IMMOBILE_RADIUS_M]
        // The noise of the GPS is not a movement.
        val isOutside = stay.map { Geodesy.distanceM(centre, it.position) - errorM(it) > radiusM }
        // One alone can be wrong.
        val hasMoved = isOutside.windowed(confirmations).any { some -> some.all { it } }
        val lasted = stay.first().fixTime - stay.last().fixTime
        return when {
            hasMoved -> {
                Reading.Clear
            }

            isOutside.first() -> {
                Reading.Between
            }

            isOutside.last() || stay.size < confirmations || lasted < rule.reach(settings) -> {
                Reading.Unconfirmed
            }

            else -> {
                val awayM = input.user?.let { Geodesy.distanceM(it.location.position, centre) }
                val isTimeApproximate = stay.last().timeApproximate
                rule.readDistance(
                    awayM,
                    AlertDetails.Stillness(stay.last().fixTime, awayM?.roundToInt(), isTimeApproximate),
                )
            }
        }
    }

    /** Back from the last position, those that cover the [duration] without gaps. */
    private fun stayOf(duration: Duration): List<PositionFix> {
        // One with little accuracy can be anywhere.
        val known = heard.filter { errorM(it) <= settings[Defaults.ALERT_MAX_UNCERTAINTY_M] }
        val start = known.firstOrNull()?.let { it.fixTime - duration } ?: return emptyList()
        val before =
            known.zipWithNext().takeWhile { (later, earlier) ->
                later.fixTime > start && later.fixTime - earlier.fixTime <= longestGap
            }
        return known.take(1) + before.map { (_, earlier) -> earlier }
    }

    /** How far the animal can be from the position. No GPS is better than `pos.uereM`. */
    private fun errorM(fix: PositionFix): Double =
        when (val uncertainty = PositionUncertainty.of(fix, settings)) {
            is PositionUncertainty.Known -> uncertainty.radiusM
            is PositionUncertainty.Unknown -> uncertainty.atLeastM + settings[Defaults.POS_UERE_M]
        }

    /** One that lies next to the user is only resting. */
    private fun AlertRule.Immobile.readDistance(
        awayM: Double?,
        details: AlertDetails,
    ): Reading {
        val minM = minDistanceFromUserM ?: settings[Defaults.ALERT_IMMOBILE_MIN_DISTANCE_FROM_USER_M]
        val clearM = minM - settings[Defaults.ALERT_LEASH_HYSTERESIS_PCT].percentOf(minM.toDouble())
        return when {
            minM == 0 -> Reading.Met(common.severity, details)
            awayM == null -> Reading.Unknown
            awayM > minM -> Reading.Met(common.severity, details)
            awayM <= clearM -> Reading.Clear
            else -> Reading.Between
        }
    }
}

/** How much of the past the rule needs, back from the last position, or zero if some positions are enough. */
internal fun AlertRule.reach(settings: AppSettings): Duration =
    when (this) {
        is AlertRule.Immobile -> duration ?: settings[Defaults.ALERT_IMMOBILE_DURATION_MIN].minutes
        is AlertRule.Speed -> sustainedFor
        else -> Duration.ZERO
    }
