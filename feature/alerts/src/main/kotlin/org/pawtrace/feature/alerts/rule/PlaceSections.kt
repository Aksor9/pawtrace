package org.pawtrace.feature.alerts.rule

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.MarkerId
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.rule.EditRuleUiState.Form
import org.pawtrace.core.designsystem.R as DesignR

/** From where the leash measures. Without markers there is nothing to choose. */
@Composable
internal fun OriginSection(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
) {
    val draft = form.draft
    if (form.markers.isEmpty()) return
    MarkerSection(R.string.leash_from, R.string.leash_from_me, form, draft.marker) {
        onEvent(EditRuleUiEvent.MarkerChosen(it))
    }
    if (draft.marker == null) {
        MarkerSection(R.string.leash_fallback, R.string.leash_no_fallback, form, draft.fallback) {
            onEvent(EditRuleUiEvent.FallbackChosen(it))
        }
    }
}

/** One of the markers, or none of them. */
@Composable
private fun MarkerSection(
    title: Int,
    none: Int,
    form: Form,
    chosen: String?,
    onChoose: (MarkerId?) -> Unit,
) = Column(Modifier.selectableGroup()) {
    SectionTitle(title)
    ChoiceRow(stringResource(none), isChosen = chosen == null) { onChoose(null) }
    form.markers.forEach { marker ->
        ChoiceRow(marker.name, isChosen = marker.id.value == chosen) { onChoose(marker.id) }
    }
}

/** Which zone, and on which way across its edge. */
@Composable
internal fun ZoneSection(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
    onNewZone: () -> Unit,
) = Column {
    SectionTitle(R.string.zone_which)
    Column(Modifier.selectableGroup()) {
        form.zones.forEach { zone ->
            ChoiceRow(zone.name, isChosen = zone.id.value == form.draft.zone) {
                onEvent(EditRuleUiEvent.ZoneChosen(zone.id))
            }
        }
    }
    if (form.zones.isEmpty()) Text(stringResource(R.string.zone_none), Modifier.padding(horizontal = Spacing.Medium))
    if (RuleProblem.NO_ZONE in form.problems) {
        Text(
            stringResource(R.string.zone_missing),
            Modifier.padding(horizontal = Spacing.Medium),
            color = MaterialTheme.colorScheme.error,
        )
    }
    OutlinedButton(
        onNewZone,
        Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small).heightIn(min = TouchTarget.Critical),
    ) {
        Icon(
            painterResource(DesignR.drawable.ic_add),
            contentDescription = null,
            Modifier.padding(end = Spacing.Small),
        )
        Text(stringResource(R.string.zone_draw))
    }
    SectionTitle(R.string.zone_when)
    Column(Modifier.selectableGroup()) {
        GeofenceTrigger.entries.forEach { trigger ->
            ChoiceRow(stringResource(trigger.label), isChosen = trigger == form.draft.trigger) {
                onEvent(EditRuleUiEvent.TriggerChosen(trigger))
            }
        }
    }
}

private val GeofenceTrigger.label: Int
    get() =
        when (this) {
            GeofenceTrigger.EXIT -> R.string.zone_exit
            GeofenceTrigger.ENTER -> R.string.zone_enter
        }
