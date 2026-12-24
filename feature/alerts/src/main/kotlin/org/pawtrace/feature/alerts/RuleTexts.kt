package org.pawtrace.feature.alerts

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.speedText
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Severity
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.pawtrace.core.designsystem.R as DesignR

@get:StringRes
internal val RuleType.title: Int
    get() =
        when (this) {
            RuleType.LEASH -> R.string.rule_leash
            RuleType.ZONE -> R.string.rule_zone
            RuleType.STALE -> R.string.rule_stale
            RuleType.BATTERY -> R.string.rule_battery
            RuleType.GATEWAY -> R.string.rule_gateway
            RuleType.SPEED -> R.string.rule_speed
        }

/** When it warns, in plain words. */
@get:StringRes
internal val RuleType.help: Int
    get() =
        when (this) {
            RuleType.LEASH -> R.string.rule_leash_help
            RuleType.ZONE -> R.string.rule_zone_help
            RuleType.STALE -> R.string.rule_stale_help
            RuleType.BATTERY -> R.string.rule_battery_help
            RuleType.GATEWAY -> R.string.rule_gateway_help
            RuleType.SPEED -> R.string.rule_speed_help
        }

/** What its limit measures, or `null` if it has none. */
internal val RuleType.measure: Measure?
    get() =
        when (this) {
            RuleType.LEASH -> Measure.DISTANCE
            RuleType.ZONE, RuleType.STALE -> null
            RuleType.BATTERY -> Measure.PERCENT
            RuleType.GATEWAY -> Measure.SECONDS
            RuleType.SPEED -> Measure.SPEED
        }

/** A value with its unit. */
@Composable
internal fun Measure.format(
    value: Int,
    units: Units,
): String =
    when (this) {
        Measure.DISTANCE -> distanceText(value.toDouble(), units)
        Measure.SPEED -> speedText(value, units)
        Measure.SECONDS -> shortDurationText(value)
        Measure.PERCENT -> stringResource(DesignR.string.battery_percent, value)
        Measure.POSITIONS -> value.toString()
    }

/** Whole minutes if it can be, because "90 s" is clearer than "1 min". */
@Composable
private fun shortDurationText(seconds: Int): String {
    val duration = seconds.seconds
    val isWhole = duration.inWholeMinutes > 0 && duration == duration.inWholeMinutes.minutes
    return if (isWhole) durationText(duration) else stringResource(R.string.alerts_seconds, seconds)
}

@get:StringRes
internal val Severity.title: Int
    get() =
        when (this) {
            Severity.INFO -> R.string.severity_info
            Severity.WARNING -> R.string.severity_warning
            Severity.CRITICAL -> R.string.severity_critical
        }

/** How it calls the user, unless they change it in the settings of the phone. */
@get:StringRes
internal val Severity.help: Int
    get() =
        when (this) {
            Severity.INFO -> R.string.severity_info_help
            Severity.WARNING -> R.string.severity_warning_help
            Severity.CRITICAL -> R.string.severity_critical_help
        }
