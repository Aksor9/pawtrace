package org.pawtrace.feature.outings.summary

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.R

/** Each one in a column. Those that do not fit are to the side. */
@Composable
internal fun Comparison(
    all: List<Compared>,
    units: Units,
) = BoxWithConstraints {
    val width = columnWidth(maxWidth, all.size)
    val scroll = rememberScrollState()
    Column {
        val names = all.map { it.name }
        Values(
            names,
            width,
            scroll,
            Modifier.clearAndSetSemantics {
                contentDescription = names.joinToString()
            },
            FontWeight.Bold,
        )
        FIGURES.forEach { figure ->
            HorizontalDivider()
            val label = stringResource(figure.label)
            val values = all.map { figure.text(it.stats, units) }
            val unknown = stringResource(R.string.compare_unknown)
            val each = names.zip(values) { name, value -> "$name: ${value ?: unknown}" }.joinToString()
            Column(Modifier.clearAndSetSemantics { contentDescription = "$label. $each" }) {
                Text(
                    label,
                    Modifier.padding(top = Spacing.Small),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Values(values, width, scroll)
            }
        }
    }
}

/** As wide as there is room for. If not all of them fit, half of one shows that there are more. */
@Composable
private fun columnWidth(
    room: Dp,
    count: Int,
): Dp {
    val size = LocalTextStyle.current.fontSize
    // The largest letters of the phone need more room.
    val narrowest = NARROWEST * with(LocalDensity.current) { size.toDp().value / size.value }
    val fitting = (room / narrowest).toInt().coerceAtLeast(1)
    return room / if (count <= fitting) count.toFloat() else maxOf(fitting - HALF, 1f)
}

/** All the lines move at once. */
@Composable
private fun Values(
    values: List<String?>,
    width: Dp,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    weight: FontWeight? = null,
) = Row(modifier.fillMaxWidth().padding(bottom = Spacing.Small).horizontalScroll(scroll)) {
    values.forEach { Text(it ?: "–", Modifier.width(width).padding(end = Spacing.Small), fontWeight = weight) }
}

/** @property text `null` if nobody knows it. */
private class Compare(
    @param:StringRes val label: Int,
    val text: @Composable (ActivityStats, Units) -> String?,
)

private val FIGURES =
    listOf(
        Compare(R.string.summary_distance) { stats, units -> distanceText(stats.distanceM, units) },
        Compare(R.string.summary_moving_time) { stats, _ -> durationText(stats.movingTime) },
        Compare(R.string.summary_moving_speed) { stats, units ->
            stats.movingSpeedKmh?.let { preciseSpeedText(it, units) }
        },
        Compare(R.string.summary_average_speed) { stats, units ->
            stats.averageSpeedKmh?.let { preciseSpeedText(it, units) }
        },
        Compare(R.string.summary_max_speed) { stats, units -> stats.maxSpeedKmh?.let { preciseSpeedText(it, units) } },
        Compare(R.string.summary_gain) { stats, units -> stats.climb?.let { altitudeText(it.gainM, units) } },
        Compare(R.string.summary_loss) { stats, units -> stats.climb?.let { altitudeText(it.lossM, units) } },
        Compare(R.string.summary_farthest) { stats, units -> stats.farthestM?.let { distanceText(it, units) } },
        Compare(R.string.compare_interval) { stats, _ -> stats.quality.interval?.let { intervalText(it) } },
        Compare(R.string.compare_coverage) { stats, _ ->
            stringResource(R.string.compare_percent, stats.quality.coveragePct)
        },
    )

private val NARROWEST = 80.dp
private const val HALF = 0.5f
