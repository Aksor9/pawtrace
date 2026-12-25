package org.pawtrace.feature.alerts.rule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.designsystem.format.measureText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.alert.RuleNumber
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.alerts.help
import org.pawtrace.feature.alerts.measure
import org.pawtrace.feature.alerts.rule.EditRuleUiState.Form

/** The numbers of the rule. An empty one follows the settings. */
@Composable
internal fun NumberSection(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
) = Column(
    Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
    Arrangement.spacedBy(Spacing.Medium),
) {
    form.draft.type.numbers.forEach { number ->
        // The text belongs to the number, and that of another type starts empty.
        key(number) { OwnNumber(number, form) { onEvent(EditRuleUiEvent.NumberChanged(number, it)) } }
    }
}

@Composable
private fun OwnNumber(
    number: RuleNumber,
    form: Form,
    onChange: (Int?) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val units = form.settings[Defaults.UI_UNITS]
    val input = NumberInput(number.measure, number.setting.range, units)
    val isRejected = RuleProblem.WRONG_NUMBER in form.problems && number in form.draft.wrongNumbers
    var text by rememberSaveable {
        mutableStateOf(
            form.draft.numbers[number]
                ?.let(input::write)
                .orEmpty(),
        )
    }
    Text(stringResource(number.help, measureText(number.measure, form.settings[number.setting], units)))
    NumberField(
        text,
        stringResource(input.unit),
        input.range,
        isWrong = isRejected || (text.isNotEmpty() && input.read(text) == null),
        Modifier.fillMaxWidth(),
    ) {
        text = it
        onChange(if (it.isEmpty()) null else input.read(it) ?: NOT_VALID)
    }
}

/** No setting of the alerts accepts it, so the rule can not be saved with it. */
private const val NOT_VALID = -1
