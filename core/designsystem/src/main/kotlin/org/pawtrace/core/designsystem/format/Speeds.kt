package org.pawtrace.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.domain.settings.Units
import java.util.Locale
import kotlin.math.roundToInt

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

/** With tenths where they matter: from 2 to 3 km/h there is a lot of difference. */
@Composable
fun preciseSpeedText(
    kmh: Double,
    units: Units,
): String = preciseSpeedQuantity(kmh, units, LocalConfiguration.current.locales[0]).text()

internal fun preciseSpeedQuantity(
    kmh: Double,
    units: Units,
    locale: Locale,
): Quantity {
    require(kmh >= 0.0 && kmh.isFinite()) { "Expected a speed" }
    val isMetric = units == Units.METRIC
    val value = if (isMetric) kmh else kmh * METERS_PER_KILOMETER / METERS_PER_MILE
    val decimals = if (value < MAX_SPEED_WITH_DECIMAL) 1 else 0
    return Quantity(value.format(decimals, locale), if (isMetric) R.string.unit_kmh else R.string.unit_mph)
}

private const val MAX_SPEED_WITH_DECIMAL = 9.95
