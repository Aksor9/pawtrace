package org.pawtrace.feature.alerts.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.pawtrace.core.designsystem.format.alertText
import org.pawtrace.core.designsystem.format.durationText
import org.pawtrace.core.designsystem.format.momentText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.format
import org.pawtrace.feature.alerts.measure
import org.pawtrace.feature.alerts.title
import kotlin.time.Duration.Companion.seconds
import org.pawtrace.core.designsystem.R as DesignR

/** Something that is happening now, and what the user can answer. */
@Composable
internal fun ActiveAlertItem(
    alert: ActiveAlert,
    state: AlertsUiState,
    onEvent: (AlertsUiEvent) -> Unit,
    onShowOnMap: (SubjectId) -> Unit,
) = Card(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
    colors = alert.event.severity.cardColors(),
) {
    val event = alert.event
    val context = LocalContext.current
    val text = context.alertText(event, alert.subjectName, state.settings[Defaults.UI_UNITS], state.now)
    Row(Modifier.padding(Spacing.Medium), Arrangement.spacedBy(Spacing.Medium)) {
        Icon(painterResource(DesignR.drawable.ic_warning), contentDescription = null)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.Small)) {
            Text(text.title, style = MaterialTheme.typography.titleMedium)
            text.text?.let { Text(it) }
            val began = stringResource(R.string.alert_began, context.momentText(event.triggeredAt, state.now))
            Text(
                stringResource(R.string.alert_severity_began, stringResource(event.severity.title), began),
                style = MaterialTheme.typography.bodyMedium,
            )
            Answers(alert, state, onEvent, onShowOnMap)
        }
    }
}

@Composable
private fun Answers(
    alert: ActiveAlert,
    state: AlertsUiState,
    onEvent: (AlertsUiEvent) -> Unit,
    onShowOnMap: (SubjectId) -> Unit,
) {
    val event = alert.event
    val context = LocalContext.current
    val until = event.snoozedUntil?.takeIf { it > state.now }
    val seenAt = event.acknowledgedAt
    if (seenAt != null) {
        Text(stringResource(R.string.alert_seen, context.momentText(seenAt, state.now)))
    } else if (until != null) {
        Text(stringResource(R.string.alert_snoozed, context.momentText(until, state.now)))
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        verticalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        if (seenAt == null) {
            Button({ onEvent(AlertsUiEvent.Acknowledged(event.id)) }, Modifier.heightIn(min = TouchTarget.Critical)) {
                Text(stringResource(R.string.alert_got_it))
            }
            if (until == null) {
                val pause = durationText(state.settings[Defaults.ALERT_SNOOZE_SEC].seconds)
                AnswerButton(stringResource(R.string.alert_snooze, pause)) { onEvent(AlertsUiEvent.Snoozed(event.id)) }
            }
        }
        event.subjectId?.let { id -> AnswerButton(stringResource(R.string.alert_map)) { onShowOnMap(id) } }
    }
}

@Composable
private fun AnswerButton(
    text: String,
    onClick: () -> Unit,
) = OutlinedButton(onClick, Modifier.heightIn(min = TouchTarget.Critical)) { Text(text) }

@Composable
private fun Severity.cardColors() =
    if (this == Severity.CRITICAL) {
        CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer)
    } else {
        CardDefaults.cardColors()
    }

/** Touching it opens the rule, and only the switch turns it off, so that nobody does it by mistake. */
@Composable
internal fun RuleRow(
    item: RuleItem,
    units: Units,
    onClick: () -> Unit,
    onSwitch: (Boolean) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
    Arrangement.spacedBy(Spacing.Medium),
    Alignment.CenterVertically,
) {
    val name = stringResource(item.type.title)
    Column(Modifier.weight(1f)) {
        Text(name)
        Text(
            item.summary(units),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Switch(item.rule.common.enabled, onSwitch, Modifier.semantics { contentDescription = name })
}

@Composable
private fun RuleItem.summary(units: Units): String {
    val limit =
        limit?.let {
            type.numbers
                .first()
                .measure
                .format(it, units)
        }
    val whom =
        when {
            !type.hasScope -> null
            audience == RuleAudience.EVERYONE -> stringResource(R.string.audience_everyone)
            names.isEmpty() -> stringResource(R.string.audience_nobody)
            else -> names.joinToString()
        }
    val moment = stringResource(if (rule.common.outingOnly) R.string.rule_in_outings else R.string.rule_always)
    return listOfNotNull(where(), limit, whom, moment).joinToString(" · ")
}

/** `null` if it is the usual, which is the user. */
@Composable
private fun RuleItem.where(): String? =
    place?.let { name ->
        val text =
            when ((rule as? AlertRule.GeofenceCrossing)?.trigger) {
                GeofenceTrigger.EXIT -> R.string.rule_leaves
                GeofenceTrigger.ENTER -> R.string.rule_enters
                null -> R.string.rule_from
            }
        stringResource(text, name)
    }
