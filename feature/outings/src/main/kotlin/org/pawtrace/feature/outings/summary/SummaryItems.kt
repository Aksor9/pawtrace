package org.pawtrace.feature.outings.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.component.BigNumber
import org.pawtrace.core.designsystem.component.SubjectAvatar
import org.pawtrace.core.designsystem.component.SubjectIcons
import org.pawtrace.core.designsystem.format.alertText
import org.pawtrace.core.designsystem.format.distanceQuantity
import org.pawtrace.core.designsystem.format.intervalText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.outing.AnimalSummary
import org.pawtrace.core.domain.outing.OutingAlert
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.outings.R

/** How far one animal went, always with how well the app could follow it (SDD §10.6). */
@Composable
internal fun AnimalCard(
    animal: AnimalSummary,
    units: Units,
) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Small)) {
        val subject = animal.subject
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = SubjectIcons.painter(subject.iconKey)
            SubjectAvatar(subject.name, Color(subject.color.value), icon = icon, photoUri = subject.photoUri)
            Text(subject.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.Large),
            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            // With a single position there is no way to measure.
            if (animal.route.interval != null) Distance(R.string.summary_distance, animal.route.distanceM, units)
            animal.farthestM?.let { Distance(R.string.summary_farthest, it, units) }
        }
        Text(animal.qualityText(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Distance(
    label: Int,
    meters: Double,
    units: Units,
) {
    val quantity = distanceQuantity(meters, units, LocalConfiguration.current.locales[0])
    BigNumber(stringResource(label), quantity.value, stringResource(quantity.unit))
}

@Composable
private fun AnimalSummary.qualityText(): String {
    val fixes = route.fixes
    val interval = route.interval
    val positions = pluralStringResource(R.plurals.summary_positions, fixes, fixes)
    return when {
        fixes == 0 -> stringResource(R.string.summary_no_positions)
        interval == null -> positions
        else -> stringResource(R.string.summary_quality, positions, intervalText(interval), coveragePct)
    }
}

@Composable
internal fun Alerts(
    alerts: List<OutingAlert>,
    state: SummaryUiState.Content,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val context = LocalContext.current
    val title = Modifier.semantics { heading() }
    Text(stringResource(R.string.summary_alerts), title, style = MaterialTheme.typography.titleMedium)
    if (alerts.isEmpty()) Text(stringResource(R.string.summary_no_alerts))
    alerts.forEach { alert ->
        val text = context.alertText(alert.event, alert.subjectName, state.units, state.now)
        val time = context.momentText(alert.event.triggeredAt, state.summary.outing.startedAt)
        Text(stringResource(R.string.summary_alert, time, text.title))
    }
}
