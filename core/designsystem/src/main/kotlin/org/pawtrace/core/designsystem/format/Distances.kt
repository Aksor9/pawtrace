package org.pawtrace.core.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

internal const val METERS_PER_KILOMETER = 1000.0
const val METERS_PER_FOOT = 0.3048
const val METERS_PER_MILE = 1609.344

/** A distance for people, for example "320 m" or "1.2 km". */
@Composable
fun distanceText(
    meters: Double,
    units: Units,
): String {
    val quantity = distanceQuantity(meters, units, LocalConfiguration.current.locales[0])
    return stringResource(R.string.quantity, quantity.value, stringResource(quantity.unit))
}

/** A number and its unit, which `BigNumber` shows with different sizes. */
data class Quantity(
    val value: String,
    @param:StringRes val unit: Int,
)

/** Only the digits that help to walk to a place: metres up to a kilometre, then tenths of a kilometre. */
fun distanceQuantity(
    meters: Double,
    units: Units,
    locale: Locale,
): Quantity {
    require(meters >= 0.0 && meters.isFinite()) { "Expected a distance" }
    val scale = if (units == Units.METRIC) DistanceScale.Metric else DistanceScale.Imperial
    val short = meters / scale.shortM
    val long = meters / scale.longM
    return when {
        short < MAX_SHORT -> Quantity(short.format(0, locale), scale.shortUnit)
        long < MAX_WITH_DECIMAL -> Quantity(long.format(1, locale), scale.longUnit)
        else -> Quantity(long.format(0, locale), scale.longUnit)
    }
}

/** A speed for people, for example "15 km/h". */
@Composable
fun speedText(
    kmh: Int,
    units: Units,
): String {
    val quantity = speedQuantity(kmh, units)
    return stringResource(R.string.quantity, quantity.value, stringResource(quantity.unit))
}

internal fun speedQuantity(
    kmh: Int,
    units: Units,
): Quantity =
    if (units == Units.METRIC) {
        Quantity("$kmh", R.string.unit_kmh)
    } else {
        Quantity("${(kmh * METERS_PER_KILOMETER / METERS_PER_MILE).roundToInt()}", R.string.unit_mph)
    }

private fun Double.format(
    decimals: Int,
    locale: Locale,
): String =
    NumberFormat
        .getNumberInstance(locale)
        .apply {
            minimumFractionDigits = 0
            maximumFractionDigits = decimals
            roundingMode = RoundingMode.HALF_UP
        }.format(this)

private enum class DistanceScale(
    val shortM: Double,
    @param:StringRes val shortUnit: Int,
    val longM: Double,
    @param:StringRes val longUnit: Int,
) {
    Metric(1.0, R.string.unit_meters, METERS_PER_KILOMETER, R.string.unit_kilometers),
    Imperial(METERS_PER_FOOT, R.string.unit_feet, METERS_PER_MILE, R.string.unit_miles),
}

/** Below what would be rounded to 1000 metres or feet. */
private const val MAX_SHORT = 999.5
private const val MAX_WITH_DECIMAL = 99.95
