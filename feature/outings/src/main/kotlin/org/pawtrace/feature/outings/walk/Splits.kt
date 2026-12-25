package org.pawtrace.feature.outings.walk

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.activity.Split
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.feature.outings.R
import kotlin.math.roundToLong
import kotlin.time.DurationUnit

/** How long each kilometre or mile took (RF-EST-07). */
@Composable
internal fun Splits(
    splits: List<Split>,
    units: Units,
) = Column {
    // With less than one, it would repeat what the summary says.
    if (splits.size < 2) return@Column
    val title = if (units == Units.METRIC) R.string.walk_splits_km else R.string.walk_splits_mile
    Text(
        stringResource(title),
        Modifier.padding(bottom = Spacing.Small).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    var untilM = 0.0
    splits.forEach { split ->
        untilM += split.distanceM
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.Small).semantics(mergeDescendants = true) {}) {
            Text(distanceText(untilM, units), Modifier.weight(1f))
            Text(
                DateUtils.formatElapsedTime(split.duration.toDouble(DurationUnit.SECONDS).roundToLong()),
                Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
            val speedKmh = Geodesy.speedKmh(split.distanceM, split.duration)
            val speed = if (speedKmh.isFinite()) preciseSpeedText(speedKmh, units) else ""
            Text(speed, Modifier.weight(1f), textAlign = TextAlign.End)
        }
    }
}
