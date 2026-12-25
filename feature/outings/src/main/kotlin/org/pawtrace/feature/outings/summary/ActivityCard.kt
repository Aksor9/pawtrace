package org.pawtrace.feature.outings.summary

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.BigNumber
import org.pawtrace.core.designsystem.component.Notice
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.distanceQuantity
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.domain.activity.DataQuality
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.outing.AnimalSummary
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.R

/** @param onOpen leads to the way of the animal, if it has one. */
@Composable
internal fun AnimalCard(
    animal: AnimalSummary,
    units: Units,
    onOpen: () -> Unit,
) = ActivityCard(
    onOpen.takeIf { animal.stats.hasWay },
    title = {
        val subject = animal.subject
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = SubjectIcons.painter(subject.iconKey)
            SubjectAvatar(subject.name, Color(subject.color.value), icon = icon, photoUri = subject.photoUri)
            Text(subject.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
    },
) {
    if (animal.isLeftOut) {
        Text(stringResource(R.string.summary_left_out))
    } else {
        Activity(animal.stats, R.string.summary_no_positions, units)
    }
}

@Composable
internal fun UserCard(
    stats: ActivityStats?,
    units: Units,
    onOpen: () -> Unit,
) = ActivityCard(
    onOpen.takeIf { stats.hasWay },
    title = {
        Text(
            stringResource(R.string.summary_you),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
    },
) { Activity(stats, R.string.summary_you_unknown, units) }

/** With a single position there is nothing to draw. */
internal val ActivityStats?.hasWay: Boolean get() = this != null && quality.fixes > 1

@Composable
private fun ActivityCard(
    onOpen: (() -> Unit)?,
    title: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = Card(Modifier.fillMaxWidth()) {
    // All of it answers to a touch. Who does not see it has the button, so it does not say everything at once.
    val action = onOpen?.let { Modifier.pointerInput(it) { detectTapGestures { _ -> it() } } } ?: Modifier
    Column(action.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        title()
        content()
        if (onOpen != null) {
            TextButton(onOpen, Modifier.heightIn(min = TouchTarget.Minimum)) {
                Text(stringResource(R.string.summary_walk))
            }
        }
    }
}

/**
 * What somebody did, always with how well the app could follow them (RF-EST-03).
 *
 * @param stats `null` until they are computed.
 */
@Composable
private fun Activity(
    stats: ActivityStats?,
    @StringRes nothing: Int,
    units: Units,
) {
    val quality = stats?.quality
    if (quality == null) {
        Text(stringResource(R.string.summary_computing))
    } else if (quality.fixes == 0) {
        Text(stringResource(nothing))
    } else {
        // With a single position there is no way to measure.
        val canMeasure = quality.interval != null
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            if (canMeasure) Distance(R.string.summary_distance, stats.distanceM, units)
            stats.farthestM?.let { Distance(R.string.summary_farthest, it, units) }
        }
        if (canMeasure) Figures(stats, units)
        Text(quality.text(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (canMeasure && quality.level == QualityLevel.LOW) Notice(stringResource(R.string.summary_poor))
    }
}

@Composable
private fun Distance(
    @StringRes label: Int,
    meters: Double,
    units: Units,
) {
    val quantity = distanceQuantity(meters, units, LocalConfiguration.current.locales[0])
    BigNumber(stringResource(label), quantity.value, stringResource(quantity.unit))
}

/** What is not known is not there. */
@Composable
private fun Figures(
    stats: ActivityStats,
    units: Units,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
    Figure(R.string.summary_moving_time, durationText(stats.movingTime))
    stats.movingSpeedKmh?.let { Figure(R.string.summary_moving_speed, preciseSpeedText(it, units)) }
    stats.averageSpeedKmh?.let { Figure(R.string.summary_average_speed, preciseSpeedText(it, units)) }
    stats.maxSpeedKmh?.let { Figure(R.string.summary_max_speed, preciseSpeedText(it, units)) }
    stats.climb?.let {
        Figure(R.string.summary_gain, altitudeText(it.gainM, units))
        Figure(R.string.summary_loss, altitudeText(it.lossM, units))
        val range =
            stringResource(
                R.string.summary_altitudes_range,
                altitudeText(it.lowestM, units),
                altitudeText(it.highestM, units),
            )
        Figure(R.string.summary_altitudes, range)
    }
}

/** With a large font, the value goes below. */
@Composable
private fun Figure(
    @StringRes label: Int,
    value: String,
) = FlowRow(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.SpaceBetween,
) {
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun DataQuality.text(): String {
    val positions = pluralStringResource(R.plurals.summary_positions, fixes, fixes)
    val interval = interval ?: return positions
    return stringResource(R.string.summary_quality, positions, intervalText(interval), coveragePct)
}
