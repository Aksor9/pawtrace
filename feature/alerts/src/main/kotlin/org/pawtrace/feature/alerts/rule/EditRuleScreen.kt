package org.pawtrace.feature.alerts.rule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.ActionButtonLarge
import org.pawtrace.core.designsystem.component.CheckRow
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.Problem
import org.pawtrace.core.designsystem.component.SectionTitle
import org.pawtrace.core.designsystem.component.SkeletonList
import org.pawtrace.core.designsystem.component.SwitchRow
import org.pawtrace.core.designsystem.component.TitleBar
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.alert.RuleAudience
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.model.Severity
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.help
import org.pawtrace.feature.alerts.rule.EditRuleUiState.Form
import org.pawtrace.feature.alerts.title

@Composable
internal fun EditRuleScreen(
    state: EditRuleUiState,
    onEvent: (EditRuleUiEvent) -> Unit,
    onBack: () -> Unit,
    onNewZone: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.imePadding()) {
    val old = (state as? Form)?.takeUnless { it.isNew }
    TitleBar(stringResource(old?.draft?.type?.title ?: R.string.rule_new), onBack = onBack)
    when (state) {
        is EditRuleUiState.Loading -> SkeletonList()
        is Form -> Form(state, onEvent, onNewZone, onDelete)
    }
}

@Composable
private fun Form(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
    onNewZone: () -> Unit,
    onDelete: () -> Unit,
) = Column {
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.Small),
        Arrangement.spacedBy(Spacing.Small),
    ) {
        if (form.isNew) TypeSection(form.draft.type) { onEvent(EditRuleUiEvent.TypeChosen(it)) }
        Text(stringResource(form.draft.type.help), Modifier.padding(horizontal = Spacing.Medium))
        NumberSection(form, onEvent)
        if (form.draft.type == RuleType.LEASH) OriginSection(form, onEvent)
        if (form.draft.type == RuleType.ZONE) ZoneSection(form, onEvent, onNewZone)
        if (form.draft.type.hasScope) AudienceSection(form, onEvent)
        SwitchRow(
            stringResource(R.string.rule_outing_only),
            form.draft.outingOnly,
            stringResource(R.string.rule_outing_only_help),
        ) { onEvent(EditRuleUiEvent.OutingOnlyChanged(it)) }
        SeveritySection(form.draft.severity) { onEvent(EditRuleUiEvent.SeverityChosen(it)) }
        if (form.canDelete) Delete(onDelete)
    }
    // Next to the button that causes it, wherever the form is scrolled to.
    form.error?.let { error ->
        Box(Modifier.padding(horizontal = Spacing.Medium)) { Problem(error) { onEvent(EditRuleUiEvent.Retried) } }
    }
    ActionButtonLarge(
        stringResource(R.string.rule_save),
        { onEvent(EditRuleUiEvent.SaveClicked) },
        Modifier.fillMaxWidth().padding(Spacing.Medium),
    )
}

/** Only for a new one, because the type is what a rule is. */
@Composable
private fun TypeSection(
    chosen: RuleType,
    onChoose: (RuleType) -> Unit,
) = Column(Modifier.selectableGroup()) {
    SectionTitle(R.string.rule_what)
    RuleType.entries.forEach { type ->
        ChoiceRow(stringResource(type.title), isChosen = type == chosen) { onChoose(type) }
    }
}

@Composable
private fun AudienceSection(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
) = Column {
    val draft = form.draft
    SectionTitle(R.string.rule_whom)
    Column(Modifier.selectableGroup()) {
        RuleAudience.entries
            // A group that does not exist can not be chosen.
            .filter { it != RuleAudience.GROUPS || form.groups.isNotEmpty() || draft.audience == it }
            .forEach { audience ->
                ChoiceRow(stringResource(audience.label), isChosen = audience == draft.audience) {
                    onEvent(EditRuleUiEvent.AudienceChosen(audience))
                }
            }
    }
    Column(Modifier.padding(start = Spacing.Large)) {
        when (draft.audience) {
            RuleAudience.EVERYONE -> {}

            RuleAudience.GROUPS -> {
                form.groups.forEach { group ->
                    CheckRow(group.name, isChecked = group.id.value in draft.groups) {
                        onEvent(EditRuleUiEvent.GroupChecked(group.id, it))
                    }
                }
            }

            RuleAudience.SUBJECTS -> {
                form.subjects.forEach { subject ->
                    CheckRow(subject.name, isChecked = subject.id.value in draft.subjects) {
                        onEvent(EditRuleUiEvent.SubjectChecked(subject.id, it))
                    }
                }
            }
        }
    }
    if (RuleProblem.NOBODY in form.problems) {
        Text(
            stringResource(R.string.rule_nobody),
            Modifier.padding(horizontal = Spacing.Medium),
            color = MaterialTheme.colorScheme.error,
        )
    }
}

private val RuleAudience.label: Int
    get() =
        when (this) {
            RuleAudience.EVERYONE -> R.string.audience_everyone
            RuleAudience.GROUPS -> R.string.audience_groups
            RuleAudience.SUBJECTS -> R.string.audience_subjects
        }

@Composable
private fun SeveritySection(
    chosen: Severity,
    onChoose: (Severity) -> Unit,
) = Column(Modifier.selectableGroup()) {
    SectionTitle(R.string.rule_how)
    Severity.entries.forEach { severity ->
        ChoiceRow(stringResource(severity.title), isChosen = severity == chosen, stringResource(severity.help)) {
            onChoose(severity)
        }
    }
}

@Composable
private fun Delete(onClick: () -> Unit) =
    TextButton(onClick, Modifier.padding(horizontal = Spacing.Small).heightIn(min = TouchTarget.Critical)) {
        Text(stringResource(R.string.rule_delete), color = MaterialTheme.colorScheme.error)
    }
