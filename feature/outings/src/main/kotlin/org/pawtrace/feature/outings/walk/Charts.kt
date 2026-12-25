package org.pawtrace.feature.outings.walk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.chart.ChartPoint
import org.pawtrace.core.designsystem.chart.TimeChart
import org.pawtrace.core.designsystem.chart.TimeSeries
import org.pawtrace.core.designsystem.component.WholeNumberSlider
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.RoutePoint
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.R
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The altitude and the speed at each moment. A finger on any of them, or the bar below, moves the same cursor.
 *
 * @param point where the cursor is.
 */
@Composable
internal fun Charts(
    state: WalkUiState.Content,
    color: Color,
    point: RoutePoint?,
    onLook: (Instant) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val (_, altitude, speed) = state.charts
    val units = state.units
    val points = state.charts.points
    val shown = PawTraceTheme.subjectColor(color)
    if (altitude == null) {
        Headline(stringResource(R.string.walk_altitude), stringResource(R.string.walk_altitude_unknown))
    } else {
        val known = points.mapNotNull { it.altitudeM }
        val range = rangeText(known, units)
        Headline(stringResource(R.string.walk_altitude), point?.altitudeM?.let { altitudeText(it, units) } ?: range)
        val ends = listOf(known.first(), known.last()).map { altitudeText(it, units) }
        val description = stringResource(R.string.walk_altitude_chart, range, ends[0], ends[1])
        TimeChart(altitude, shown, description, cursor = { altitude.at(point) }, onCursor = onLook)
    }
    if (speed != null) {
        val top = stringResource(R.string.walk_speed_top, preciseSpeedText(points.maxOf { it.speedKmh ?: 0.0 }, units))
        Headline(stringResource(R.string.walk_speed), point?.speedKmh?.let { preciseSpeedText(it, units) } ?: top)
        val description = stringResource(R.string.walk_speed_chart, top)
        TimeChart(speed, shown, description, cursor = { speed.at(point) }, onCursor = onLook)
    }
    val context = LocalContext.current
    val start = points.first().time
    val moment =
        point?.let {
            stringResource(R.string.walk_moment, context.momentText(it.time, start), distanceText(it.distanceM, units))
        }
    val hint = stringResource(R.string.walk_hint)
    // It moves at the same pace as the charts, also where nothing arrived.
    WholeNumberSlider(
        value = point?.let { (it.time - start).inWholeSeconds.toInt() } ?: 0,
        range = 0..(points.last().time - start).inWholeSeconds.toInt().coerceAtLeast(1),
        name = stringResource(R.string.walk_cursor),
        text = listOfNotNull(moment, point?.let { valuesText(it, units) }).joinToString().ifEmpty { hint },
        onChange = { onLook(start + it.seconds) },
    )
    Text(moment ?: hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The altitude and the speed there, for those who do not see the charts. */
@Composable
private fun valuesText(
    point: RoutePoint,
    units: Units,
): String {
    val altitude = point.altitudeM?.let { altitudeText(it, units) }
    return listOfNotNull(altitude, point.speedKmh?.let { preciseSpeedText(it, units) }).joinToString()
}

@Composable
private fun rangeText(
    altitudesM: List<Double>,
    units: Units,
) = stringResource(
    R.string.summary_altitudes_range,
    altitudeText(altitudesM.min(), units),
    altitudeText(altitudesM.max(), units),
)

/** The cursor is at the same moment in all the charts, but not all of them know the value then. */
private fun TimeSeries.at(point: RoutePoint?): ChartPoint? =
    point?.let { lines.flatten().find { it.time == point.time } }
