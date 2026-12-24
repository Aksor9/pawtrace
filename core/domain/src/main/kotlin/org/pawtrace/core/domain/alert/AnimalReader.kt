package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.freshness.FreshnessCalculator
import org.pawtrace.core.domain.freshness.FreshnessThresholds
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.Severity
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Reads the rules about one animal. */
internal class AnimalReader(
    val animal: WatchedAnimal,
    private val input: AlertInput,
) {
    private val settings = input.settings
    private val thresholds = FreshnessThresholds.of(expectedInterval(), animal.own, settings)

    /** The node database is old, so it neither fires nor resolves an alert (REV-04). */
    private val heard = animal.fixes.filter { it.source != PositionSource.NODEDB }

    /**
     * What says where the animal is now. An old position does not, and that is what the rule of no signal is
     * for. Those before it only confirm it, so they can be older.
     */
    private val recent =
        if (heard.isEmpty() || heard.first().age() > thresholds.stale) {
            emptyList()
        } else {
            heard.takeWhile { it.age() <= thresholds.lost }
        }

    private val places = PlaceReader(animal, recent, input)

    fun read(rule: AlertRule): Reading =
        when (rule) {
            is AlertRule.LeashDistance -> places.readLeash(rule)

            is AlertRule.GeofenceCrossing -> places.readGeofence(rule)

            is AlertRule.Speed -> places.readSpeed(rule)

            is AlertRule.StalePosition -> readSilence(rule)

            is AlertRule.LowBattery -> readBattery(rule)

            is AlertRule.Immobile -> readStillness(rule)

            // It is not about the animals.
            is AlertRule.GatewayDisconnected -> Reading.Unknown
        }

    /**
     * Until the app knows the pace of a collar, it can be a new one that at rest reports every 15 minutes, and
     * then a silence means nothing.
     */
    private fun expectedInterval(): Duration {
        val cautious =
            settings[Defaults.ALERT_UNKNOWN_PACE_SILENCE_SEC].seconds / animal.own.staleAfterIntervals.value
        return if (animal.pace.isKnown) animal.pace.interval else maxOf(animal.pace.interval, cautious)
    }

    /** What the tracker did on another animal says nothing about this one. */
    private fun readStillness(rule: AlertRule.Immobile): Reading {
        val own = heard.filter { it.subjectId == animal.subject.id }
        return if (recent.isEmpty()) Reading.Unknown else StillnessReader(own, thresholds.lost, input).read(rule)
    }

    private fun PositionFix.age(): Duration = FreshnessCalculator.age(this, input.now)

    /** The silence of the app is not that of the animal, so it only counts while the gateway listens. */
    private fun readSilence(rule: AlertRule.StalePosition): Reading {
        val latest = heard.firstOrNull()
        val listened = (input.link as? GatewayLink.Listening)?.let { input.now - it.since } ?: Duration.ZERO
        val age = latest?.age() ?: Duration.ZERO
        val silence = minOf(age, input.now - input.watchingSince)
        return when {
            latest == null -> {
                Reading.Unknown
            }

            age <= thresholds.stale -> {
                Reading.Clear
            }

            // After a cut, the animal needs some time to say something.
            listened < thresholds.live -> {
                Reading.Unknown
            }

            silence <= thresholds.stale -> {
                Reading.Between
            }

            else -> {
                val severity = if (silence > thresholds.lost) Severity.CRITICAL else rule.common.severity
                Reading.Met(maxOf(severity, rule.common.severity), AlertDetails.Silence(latest.fixTime))
            }
        }
    }

    private fun readBattery(rule: AlertRule.LowBattery): Reading {
        val percent = animal.batteryPct ?: return Reading.Unknown
        val limit = rule.thresholdPct ?: animal.own.lowBatteryPct.value
        return when {
            percent <= limit -> Reading.Met(rule.common.severity, AlertDetails.BatteryLevel(percent))
            percent > limit + settings[Defaults.ALERT_LOW_BATTERY_HYSTERESIS_PCT] -> Reading.Clear
            else -> Reading.Between
        }
    }
}
