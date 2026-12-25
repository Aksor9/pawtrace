package org.pawtrace.core.domain.search

import org.pawtrace.core.domain.hardware.BatteryProfile
import org.pawtrace.core.domain.hardware.ChargePoint
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Telemetry
import kotlin.time.Duration.Companion.hours
import kotlin.time.DurationUnit

/** What the battery of a collar has been doing lately. */
internal data class BatteryTrend(
    val levelPct: Double,
    /** Always more than 0. */
    val pctPerHour: Double,
)

/**
 * From when the battery was fullest, because while it charges it says nothing about what the collar uses.
 *
 * @param history oldest first.
 * @param battery with the curve of its model, the voltage says more than the whole percentages of the collar.
 * @return `null` if there is less than `search.batteryTrendMinHours`, or if the battery does not go down.
 */
internal fun batteryTrend(
    history: List<Telemetry>,
    battery: BatteryProfile?,
    settings: AppSettings,
): BatteryTrend? {
    val levels = history.mapNotNull { report -> report.levelPct(battery)?.let { report.rxTime to it } }
    val fullest = levels.maxOfOrNull { it.second } ?: return null
    val using = levels.drop(levels.indexOfLast { it.second == fullest })
    val hours = using.map { (time, _) -> (time - using.first().first).toDouble(DurationUnit.HOURS) }
    val pctPerHour =
        if (hours.last().hours < settings[Defaults.SEARCH_BATTERY_TREND_MIN_HOURS].hours) {
            0.0
        } else {
            -slope(hours, using.map { it.second })
        }
    return BatteryTrend(using.last().second, pctPerHour).takeIf { it.pctPerHour > 0 }
}

/** Of the line that is closest to all the points. A single report can be wrong by some percent. */
private fun slope(
    x: List<Double>,
    y: List<Double>,
): Double {
    val meanX = x.average()
    val meanY = y.average()
    val together = x.zip(y) { a, b -> (a - meanX) * (b - meanY) }.sum()
    return together / x.sumOf { (it - meanX) * (it - meanX) }
}

private fun Telemetry.levelPct(battery: BatteryProfile?): Double? =
    millivolts?.let { battery?.curve?.percentAt(it) } ?: batteryPct?.toDouble()

/** @receiver from full to empty. */
private fun List<ChargePoint>.percentAt(millivolts: Double): Double {
    val below = indexOfFirst { it.millivolts <= millivolts }
    return when (below) {
        0 -> {
            first().percent.toDouble()
        }

        -1 -> {
            last().percent.toDouble()
        }

        else -> {
            val high = this[below - 1]
            val low = this[below]
            val part = (millivolts - low.millivolts) / (high.millivolts - low.millivolts)
            low.percent + part * (high.percent - low.percent)
        }
    }
}
