package org.pawtrace.core.designsystem.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.axis.BaseAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerDimensions
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import org.pawtrace.core.designsystem.format.format
import org.pawtrace.core.designsystem.format.momentText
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

@Composable
private fun rememberLabel() =
    rememberAxisLabelComponent(
        MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        margins = Insets.Zero,
        padding = remember { Insets(horizontal = LABEL_GAP, vertical = LABEL_GAP / 2) },
    )

/** Puts an hour only where it fits. */
private class TimePlacer(
    private val start: Instant,
) : HorizontalAxis.ItemPlacer {
    override fun getLabelValues(
        context: CartesianDrawingContext,
        visibleXRange: ClosedFloatingPointRange<Double>,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ): List<Double> {
        val width = context.layerBounds.width
        val length = fullXRange.endInclusive - fullXRange.start
        val half = length * maxLabelWidth / width / 2
        val period = start + fullXRange.start.seconds..start + fullXRange.endInclusive.seconds
        return timeTicks(period, most = (width / maxLabelWidth).toInt())
            .map { (it - start).inWholeSeconds.toDouble() }
            .filter { it - half >= fullXRange.start && it + half <= fullXRange.endInclusive }
    }

    /** The longest one can be at any moment, and these are far from each other. */
    override fun getWidthMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
    ) = listOf(fullXRange.start, fullXRange.endInclusive)

    override fun getHeightMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ) = listOf(fullXRange.start)

    override fun getStartLayerMargin(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        tickThickness: Float,
        maxLabelWidth: Float,
    ) = 0f

    override fun getEndLayerMargin(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        tickThickness: Float,
        maxLabelWidth: Float,
    ) = 0f
}

private const val GUIDELINE_ALPHA = 0.2f
private const val LONGEST_VALUE = 8_888.0
private val LABEL_GAP = 4.dp
