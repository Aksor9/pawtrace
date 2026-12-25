package org.pawtrace.core.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.Units
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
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

/** How far from the real place a position can be. */
@Composable
fun accuracyText(
    uncertainty: PositionUncertainty,
    units: Units,
): String =
    when (uncertainty) {
        is PositionUncertainty.Known -> {
            stringResource(R.string.accuracy_known, distanceText(uncertainty.radiusM, units))
        }

        is PositionUncertainty.Unknown -> {
            stringResource(R.string.accuracy_unknown)
        }
    }

/**
 * How much higher than the user something is.
 *
 * @param meters negative if it is lower. The height is the worst of what a GPS says, so it is rounded.
 */
@Composable
fun heightText(
    meters: Double,
    units: Units,
): String {
    val about = (abs(meters) / HEIGHT_STEP_M).roundToInt() * HEIGHT_STEP_M
    return when {
        about == 0.0 -> stringResource(R.string.height_same)
        meters > 0 -> stringResource(R.string.height_above, distanceText(about, units))
        else -> stringResource(R.string.height_below, distanceText(about, units))
    }
}

/** An altitude or a climb, always in metres or feet. */
@Composable
fun altitudeText(
    meters: Double,
    units: Units,
): String = altitudeQuantity(meters, units, LocalConfiguration.current.locales[0]).text()

internal fun altitudeQuantity(
    meters: Double,
    units: Units,
    locale: Locale,
): Quantity =
    if (units == Units.METRIC) {
        Quantity(meters.format(0, locale), R.string.unit_meters)
    } else {
        Quantity((meters / METERS_PER_FOOT).format(0, locale), R.string.unit_feet)
    }

@Composable
internal fun Quantity.text() = stringResource(R.string.quantity, value, stringResource(unit))

internal fun Double.format(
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

private const val HEIGHT_STEP_M = 10.0

/** Below what would be rounded to 1000 metres or feet. */
private const val MAX_SHORT = 999.5
private const val MAX_WITH_DECIMAL = 99.95
