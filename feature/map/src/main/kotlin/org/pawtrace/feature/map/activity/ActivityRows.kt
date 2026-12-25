package org.pawtrace.feature.map.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.pawtrace.core.designsystem.format.altitudeText
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.preciseSpeedText
import org.pawtrace.core.designsystem.format.shortDayText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.activity.ActivityRecord
import org.pawtrace.core.domain.activity.ActivityRoute
import org.pawtrace.core.domain.activity.AnimalOuting
import org.pawtrace.core.domain.activity.QualityLevel
import org.pawtrace.core.domain.activity.RecordKind
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.mapui.RouteShape
import org.pawtrace.core.mapui.content.toLines
import org.pawtrace.core.model.OutingId
import org.pawtrace.feature.map.R
import org.pawtrace.core.designsystem.R as DesignR

/** It leads to the outing in which the animal did it. */
@Composable
internal fun RecordRow(
    record: ActivityRecord,
    units: Units,
    onOpen: () -> Unit,
) = ActivityRow(
    onOpen,
    picture = { Icon(painterResource(DesignR.drawable.ic_star), contentDescription = null) },
    title = stringResource(record.kind.label),
    texts = listOf(record.by.outing.name, LocalContext.current.shortDayText(record.by.outing.startedAt)),
    value = record.text(units),
    isPoor = record.by.isPoor,
)

@Composable
internal fun OutingRow(
    one: AnimalOuting,
    name: String,
    color: Color,
    units: Units,
    routeIn: suspend (OutingId) -> ActivityRoute?,
    onOpen: () -> Unit,
) = ActivityRow(
    onOpen,
    picture = {
        // Again if the user edits the outing, because then what it did changes too.
        val route by produceState<ActivityRoute?>(null, one) { value = routeIn(one.outing.id) }
        val lines = route?.toLines(name, color).orEmpty()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)) {
            RouteShape(lines, description = "", Modifier.fillMaxSize(), width = 2.dp, margin = Spacing.Small)
        }
    },
    title = one.outing.name,
    texts =
        listOf(
            LocalContext.current.shortDayText(one.outing.startedAt),
            "${stringResource(R.string.activity_moving)}: ${durationText(one.stats.movingTime)}",
        ),
    value = distanceText(one.stats.distanceM, units),
    isPoor = one.isPoor,
)

private val AnimalOuting.isPoor: Boolean get() = stats.quality.level == QualityLevel.LOW

private val RecordKind.label
    get() =
        when (this) {
            RecordKind.DISTANCE -> R.string.record_distance
            RecordKind.GAIN -> R.string.record_gain
            RecordKind.SPEED -> R.string.record_speed
            RecordKind.FARTHEST -> R.string.record_farthest
        }

@Composable
private fun ActivityRecord.text(units: Units): String =
    when (kind) {
        RecordKind.DISTANCE, RecordKind.FARTHEST -> distanceText(value, units)
        RecordKind.GAIN -> altitudeText(value, units)
        RecordKind.SPEED -> preciseSpeedText(value, units)
    }

@Composable
private fun ActivityRow(
    onOpen: () -> Unit,
    picture: @Composable () -> Unit,
    title: String,
    texts: List<String>,
    value: String,
    isPoor: Boolean,
) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(onClick = onOpen)
        .heightIn(min = TouchTarget.Critical)
        .inset(),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    Box(Modifier.size(PICTURE), Alignment.Center) { picture() }
    Column(Modifier.weight(1f)) {
        // With a large font, the value goes below.
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        val doubt = if (isPoor) stringResource(R.string.activity_little_data) else null
        (texts + doubt).filterNotNull().forEach {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private val PICTURE = 56.dp
