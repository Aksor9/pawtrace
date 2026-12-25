package org.pawtrace.core.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** A value of the settings with its unit. */
@Composable
fun measureText(
    measure: Measure,
    value: Int,
    units: Units,
): String =
    when (measure) {
        Measure.DISTANCE -> distanceText(value.toDouble(), units)
        Measure.KILOMETERS -> distanceText(value * METERS_PER_KILOMETER, units)
        Measure.SPEED -> speedText(value, units)
        Measure.SECONDS -> exactDurationText(value.seconds)
        Measure.MINUTES -> exactDurationText(value.minutes)
        Measure.HOURS -> exactDurationText(value.hours)
        Measure.PERCENT -> stringResource(R.string.battery_percent, value)
        else -> measureText(measure, value.toDouble(), units)
    }

/** As the other one, for those that can have decimals. */
@Composable
fun measureText(
    measure: Measure,
    value: Double,
    units: Units,
): String {
    val number = value.format(MAX_DECIMALS, LocalConfiguration.current.locales[0])
    return when (measure) {
        Measure.SPEED -> preciseSpeedText(value, units)
        Measure.DAYS -> pluralStringResource(R.plurals.value_days, value.roundToInt(), number)
        Measure.TIMES -> stringResource(R.string.value_times, number)
        else -> measure.symbol?.let { stringResource(R.string.quantity, number, stringResource(it)) } ?: number
    }
}

private val Measure.symbol: Int?
    @StringRes get() =
        when (this) {
            Measure.MILLISECONDS -> R.string.unit_milliseconds
            Measure.MEGABYTES -> R.string.unit_megabytes
            Measure.BYTES -> R.string.unit_bytes
            Measure.DECIBELS -> R.string.unit_decibels
            Measure.DBM -> R.string.unit_dbm
            Measure.BITS -> R.string.unit_bits
            else -> null
        }

/** Whole hours or minutes if it can be, because "90 s" is clearer than "1 min". */
@Composable
private fun exactDurationText(duration: Duration): String =
    when {
        duration == Duration.ZERO -> stringResource(R.string.duration_minutes, 0)
        duration == duration.inWholeHours.hours -> stringResource(R.string.duration_whole_hours, duration.inWholeHours)
        duration == duration.inWholeMinutes.minutes -> durationText(duration)
        else -> stringResource(R.string.duration_seconds, duration.inWholeSeconds)
    }

private const val MAX_DECIMALS = 2
