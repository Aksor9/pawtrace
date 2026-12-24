package org.pawtrace.core.mapui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.METERS_PER_FOOT
import org.pawtrace.core.designsystem.format.METERS_PER_MILE
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.grid.RoundNumbers

/** A round distance and how long it is on the map. */
@Composable
fun ScaleBar(
    metersPerDp: Double,
    units: Units,
    modifier: Modifier = Modifier,
) {
    val lengthM = scaleLengthM(metersPerDp * MAX_WIDTH.value, units)
    val text = distanceText(lengthM, units)
    val description = stringResource(R.string.scale_description, text)
    val ink = MaterialTheme.colorScheme.onBackground
    val halo = MaterialTheme.colorScheme.background
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge)
        Canvas(Modifier.width((lengthM / metersPerDp).toFloat().dp).height(HEIGHT)) {
            val edge = HALO_WIDTH.toPx() / 2
            val bottom = size.height - edge
            val bar =
                Path().apply {
                    moveTo(edge, edge)
                    lineTo(edge, bottom)
                    lineTo(size.width - edge, bottom)
                    lineTo(size.width - edge, edge)
                }
            listOf(halo to HALO_WIDTH, ink to LINE_WIDTH).forEach { (color, width: Dp) ->
                drawPath(bar, color, style = Stroke(width.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

/** The longest round distance up to [maxM]. */
internal fun scaleLengthM(
    maxM: Double,
    units: Units,
): Double {
    val unitM =
        when (units) {
            Units.METRIC -> 1.0
            Units.IMPERIAL -> if (maxM >= METERS_PER_MILE * MIN_MILES) METERS_PER_MILE else METERS_PER_FOOT
        }
    return RoundNumbers.atMost(maxM / unitM) * unitM
}

private val MAX_WIDTH = 96.dp
private val HEIGHT = 8.dp
private val LINE_WIDTH = 2.dp
private val HALO_WIDTH = 4.dp

/** Shorter distances are in feet. */
private const val MIN_MILES = 0.2
