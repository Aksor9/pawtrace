package org.pawtrace.feature.alerts.rule

import androidx.annotation.StringRes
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
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.alert.RuleProblem
import org.pawtrace.core.domain.alert.RuleType
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.alerts.R
import org.pawtrace.feature.alerts.format
import org.pawtrace.feature.alerts.measure
import org.pawtrace.feature.alerts.rule.EditRuleUiState.Form

/** The numbers of the rule. An empty one follows the settings. */
@Composable
internal fun LimitSection(
    form: Form,
    onEvent: (EditRuleUiEvent) -> Unit,
) {
    val type = form.draft.type
    val units = form.settings[Defaults.UI_UNITS]
    val setting = type.limit
    val measure = type.measure
    // The text belongs to the type, and another one starts empty.
    key(type) {
        Column(
            Modifier.padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
            Arrangement.spacedBy(Spacing.Medium),
        ) {
            if (setting != null && measure != null) {
                val help = if (type in ofEachAnimal) R.string.limit_of_each_animal else R.string.limit_of_settings
                OwnNumber(
                    Limit(setting, measure, form.settings[setting], units, help),
                    form.draft.limit,
                    isWrong = RuleProblem.WRONG_LIMIT in form.problems,
                ) { onEvent(EditRuleUiEvent.LimitChanged(it)) }
            }
            if (type == RuleType.SPEED) {
                val sustained = Defaults.ALERT_SPEED_SUSTAINED_SEC
                OwnNumber(
                    Limit(sustained, Measure.SECONDS, form.settings[sustained], units, R.string.limit_duration),
                    form.draft.sustainedSec,
                    isWrong = RuleProblem.WRONG_DURATION in form.problems,
                ) { onEvent(EditRuleUiEvent.DurationChanged(it)) }
            }
        }
    }
}

/** Those that an animal can have in its own settings. */
private val ofEachAnimal = setOf(RuleType.LEASH, RuleType.BATTERY)

private class Limit(
    val setting: IntSetting,
    val measure: Measure,
    val inherited: Int,
    val units: Units,
    /** Says what it is worth if the user writes nothing. */
    @param:StringRes val help: Int,
)

@Composable
private fun OwnNumber(
    limit: Limit,
    value: Int?,
    isWrong: Boolean,
    onChange: (Int?) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val input = NumberInput(limit.measure, limit.setting.range, limit.units)
    var text by rememberSaveable { mutableStateOf(value?.let(input::write).orEmpty()) }
    Text(stringResource(limit.help, limit.measure.format(limit.inherited, limit.units)))
    NumberField(
        text,
        stringResource(input.unit),
        input.range,
        isWrong = isWrong || (text.isNotEmpty() && input.read(text) == null),
        Modifier.fillMaxWidth(),
    ) {
        text = it
        onChange(if (it.isEmpty()) null else input.read(it) ?: NOT_VALID)
    }
}

/** No setting of the alerts accepts it, so the rule can not be saved with it. */
private const val NOT_VALID = 0
