package org.pawtrace.core.designsystem.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.BaseAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import org.pawtrace.core.designsystem.format.format
import org.pawtrace.core.designsystem.format.momentText
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The numbers, without their unit, and a thin line behind the chart at each one. */
@Composable
internal fun rememberValueAxis(scale: ValueScale): VerticalAxis<Axis.Position.Vertical.Start> {
    val locale = LocalConfiguration.current.locales[0]
    return VerticalAxis.rememberStart(
        line = null,
        label = rememberLabel(),
        valueFormatter =
            remember(scale, locale) {
                CartesianValueFormatter { _, value, _ -> value.format(scale.decimals, locale) }
            },
        tick = null,
        guideline =
            rememberAxisGuidelineComponent(
                Fill(MaterialTheme.colorScheme.onSurface.copy(alpha = GUIDELINE_ALPHA)),
                shape = RectangleShape,
            ),
        itemPlacer = remember(scale) { VerticalAxis.ItemPlacer.step({ scale.step }) },
        // The same for all the charts, so that a moment is in the same place in all of them.
        size = remember(locale) { BaseAxis.Size.Text(LONGEST_VALUE.format(0, locale)) },
    )
}

/** The hours. The chart counts in seconds from the [start]. */
@Composable
internal fun rememberTimeAxis(start: Instant): HorizontalAxis<Axis.Position.Horizontal.Bottom> {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return HorizontalAxis.rememberBottom(
        line = null,
        label = rememberLabel(),
        valueFormatter =
            remember(start, context, configuration) {
                CartesianValueFormatter { _, x, _ -> (start + x.seconds).let { context.momentText(it, it) } }
            },
        tick = null,
        guideline = null,
        itemPlacer = remember(start) { TimePlacer(start) },
    )
}

/** Only some bars have a text, because there is no room for more. The chart counts them from zero. */
@Composable
internal fun rememberBarAxis(labels: Map<Int, String>): HorizontalAxis<Axis.Position.Horizontal.Bottom> =
    HorizontalAxis.rememberBottom(
        line = null,
        label = rememberLabel(),
        valueFormatter =
            remember(labels) { CartesianValueFormatter { _, x, _ -> labels.getValue(x.roundToInt()) } },
        tick = null,
        guideline = null,
        itemPlacer = remember(labels) { BarPlacer(labels.keys.sorted().map { it.toDouble() }) },
    )

@Composable
private fun rememberLabel() =
    rememberAxisLabelComponent(
        MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        margins = Insets.Zero,
        padding = remember { Insets(horizontal = LABEL_GAP, vertical = LABEL_GAP / 2) },
    )

private const val GUIDELINE_ALPHA = 0.2f
private const val LONGEST_VALUE = 8_888.0
private val LABEL_GAP = 4.dp
