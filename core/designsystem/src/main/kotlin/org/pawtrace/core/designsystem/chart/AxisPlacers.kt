package org.pawtrace.core.designsystem.chart

import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerDimensions
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Without lines or margins of its own. */
internal abstract class PlainPlacer : HorizontalAxis.ItemPlacer {
    override fun getHeightMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ) = getWidthMeasurementLabelValues(context, layerDimensions, fullXRange)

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

/** Puts an hour only where it fits. */
internal class TimePlacer(
    private val start: Instant,
) : PlainPlacer() {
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
}

/** Under the bars that have a text, except where it would touch the one before. */
internal class BarPlacer(
    private val labelled: List<Double>,
) : PlainPlacer() {
    override fun getLabelValues(
        context: CartesianDrawingContext,
        visibleXRange: ClosedFloatingPointRange<Double>,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ): List<Double> {
        val length = fullXRange.endInclusive - fullXRange.start
        return spaced(labelled, length * maxLabelWidth / context.layerBounds.width)
    }

    override fun getWidthMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
    ) = labelled

    /** The first text and the last one can be wider than their bars, so they need room at the sides. */
    override fun getFirstLabelValue(
        context: CartesianMeasuringContext,
        maxLabelWidth: Float,
    ) = labelled.first()

    override fun getLastLabelValue(
        context: CartesianMeasuringContext,
        maxLabelWidth: Float,
    ) = labelled.last()
}

/** Those of [values], in order, that are at least [distance] away from the one before. */
internal fun spaced(
    values: List<Double>,
    distance: Double,
): List<Double> =
    values.fold(emptyList()) { kept, value ->
        if (kept.isEmpty() || value - kept.last() >= distance) kept + value else kept
    }
