package org.pawtrace.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.R
import org.pawtrace.core.designsystem.format.compassText
import org.pawtrace.core.designsystem.format.distanceQuantity
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.settings.Units
import kotlin.math.roundToInt

/** A figure to read at a glance (SDD §14.4). Screen readers say it whole: "Distance, 320 m". */
@Composable
fun BigNumber(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    size: BigNumberSize = BigNumberSize.SHEET,
) {
    val type = MaterialTheme.typography
    val (valueStyle, unitStyle) =
        when (size) {
            BigNumberSize.SHEET -> type.headlineMedium to type.titleMedium
            BigNumberSize.NAVIGATION -> type.displayLarge to type.headlineMedium
        }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, color = muted, style = type.labelLarge)
        // With a very large font the unit goes below instead of out of the screen.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
            Text(value, Modifier.alignByBaseline(), style = valueStyle, maxLines = 1, softWrap = false)
            Text(unit, Modifier.alignByBaseline(), color = muted, style = unitStyle, maxLines = 1)
        }
    }
}

/** From the user. */
@Composable
fun DistanceNumber(
    meters: Double,
    units: Units,
    size: BigNumberSize = BigNumberSize.SHEET,
) {
    val quantity = distanceQuantity(meters, units, LocalConfiguration.current.locales[0])
    BigNumber(stringResource(R.string.distance), quantity.value, stringResource(quantity.unit), size = size)
}

/** From the user, clockwise from the true north. It needs no compass. */
@Composable
fun DirectionNumber(
    bearingDeg: Double,
    size: BigNumberSize = BigNumberSize.SHEET,
) {
    val degrees = stringResource(R.string.degrees, bearingDeg.roundToInt().mod(FULL_TURN))
    BigNumber(stringResource(R.string.direction), degrees, compassText(bearingDeg), size = size)
}

enum class BigNumberSize {
    /** At least 20 sp, for a sheet with several numbers. */
    SHEET,

    /** At least 48 sp, for the number that guides the user. */
    NAVIGATION,
}

private const val FULL_TURN = 360
