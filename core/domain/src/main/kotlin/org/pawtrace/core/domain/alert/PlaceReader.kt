package org.pawtrace.core.domain.alert

import org.pawtrace.core.common.percentOf
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.geo.contains
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Severity
import kotlin.math.roundToInt
import kotlin.time.Duration

/**
 * Reads the rules about where an animal is.
 *
 * @param recent its positions that still say something about now, newest first.
 */
internal class PlaceReader(
    private val animal: WatchedAnimal,
    private val recent: List<PositionFix>,
    private val input: AlertInput,
) {
    private val settings = input.settings
    private val confirmations = settings[Defaults.ALERT_CONFIRM_FIXES]

    fun readLeash(rule: AlertRule.LeashDistance): Reading {
        val origin = placeOf(rule.reference)
        if (origin == null || recent.isEmpty()) return Reading.Unknown
        val limitM = (rule.maxDistanceM ?: animal.own.leashDistanceM.value).toDouble()
        val criticalM = limitM * settings[Defaults.ALERT_LEASH_CRITICAL_MULTIPLIER]
        val clearM = limitM - settings[Defaults.ALERT_LEASH_HYSTERESIS_PCT].percentOf(limitM)
        val away = recent.take(confirmations).map { Away(Geodesy.distanceM(origin, it.position), doubtM(it)) }
        return confirm(
            isMet = away.map { it.isBeyond(limitM) },
            isClear = away.map { it.isWithin(clearM) },
        ) {
            val severity = if (away.all { it.isBeyond(criticalM) }) Severity.CRITICAL else rule.common.severity
            val details =
                AlertDetails.Distance(
                    distanceM = away.first().distanceM.roundToInt(),
                    limitM = limitM.roundToInt(),
                    origin = originOf(rule.reference),
                    isTimeApproximate = recent.first().timeApproximate,
                )
            Reading.Met(maxOf(severity, rule.common.severity), details)
        }
    }

    private fun placeOf(reference: LeashReference): LatLonE7? =
        when (reference) {
            LeashReference.User -> input.user?.location?.position
            is LeashReference.Marker -> input.places.markers[reference.id]
        }

    private fun originOf(reference: LeashReference): DistanceOrigin =
        when {
            reference is LeashReference.Marker -> DistanceOrigin.MARKER
            input.user?.source == UserPlaceSource.GATEWAY -> DistanceOrigin.GATEWAY
            else -> DistanceOrigin.PHONE
        }

    /** An animal that was already outside when the rule began is outside too. */
    fun readGeofence(rule: AlertRule.GeofenceCrossing): Reading {
        val geofence = input.places.geofences[rule.geofenceId]
        // One with little accuracy can be on either side.
        val fixes = recent.filter { doubtM(it) == 0.0 }.take(confirmations)
        if (geofence == null || fixes.isEmpty()) return Reading.Unknown
        val isMet =
            fixes.map { fix ->
                val isInside = fix.position in geofence.shape
                if (rule.trigger == GeofenceTrigger.ENTER) isInside else !isInside
            }
        return confirm(isMet, isClear = isMet.map { !it }) {
            val details = AlertDetails.Crossing(geofence.name, rule.trigger, fixes.first().timeApproximate)
            Reading.Met(rule.common.severity, details)
        }
    }

    /**
     * From one position to the next one, because the tracker does not always say its speed (REV-02). As it is a
     * straight line, the animal was at least this fast.
     */
    fun readSpeed(rule: AlertRule.Speed): Reading {
        val legs = recent.zipWithNext(::Leg).takeWhile { it.kmh <= animal.own.maxSpeedKmh.value }
        val latest = legs.firstOrNull() ?: return Reading.Unknown
        val fast = legs.takeWhile { it.kmh > rule.thresholdKmh }
        val lasted = fast.fold(Duration.ZERO) { sum, leg -> sum + leg.duration }
        return when {
            fast.isEmpty() -> {
                Reading.Clear
            }

            fast.size < confirmations || lasted < rule.sustainedFor -> {
                Reading.Unconfirmed
            }

            else -> {
                Reading.Met(rule.common.severity, AlertDetails.Pace(latest.kmh.roundToInt()))
            }
        }
    }

    /**
     * Several positions have to say the same, to start and to end, because one alone can be wrong.
     *
     * @param isMet for each of the last positions, newest first.
     */
    private fun confirm(
        isMet: List<Boolean>,
        isClear: List<Boolean>,
        met: () -> Reading.Met,
    ): Reading {
        val areEnough = isMet.size >= confirmations
        return when {
            areEnough && isMet.all { it } -> met()
            isMet.first() -> Reading.Unconfirmed
            areEnough && isClear.all { it } -> Reading.Clear
            else -> Reading.Between
        }
    }

    /** How far the animal can really be from a position with little accuracy (§13.5). The others count as exact. */
    private fun doubtM(fix: PositionFix): Double {
        val radiusM =
            when (val uncertainty = PositionUncertainty.of(fix, settings)) {
                is PositionUncertainty.Known -> uncertainty.radiusM
                is PositionUncertainty.Unknown -> uncertainty.atLeastM
            }
        return if (radiusM > settings[Defaults.ALERT_MAX_UNCERTAINTY_M]) radiusM else 0.0
    }

    private class Away(
        val distanceM: Double,
        val doubtM: Double,
    ) {
        fun isBeyond(limitM: Double) = distanceM - doubtM > limitM

        fun isWithin(limitM: Double) = distanceM + doubtM <= limitM
    }

    private class Leg(
        end: PositionFix,
        start: PositionFix,
    ) {
        val duration = end.fixTime - start.fixTime
        val kmh = Geodesy.speedKmh(start.position, end.position, duration)
    }
}
