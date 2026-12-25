package org.pawtrace.feature.subjects.edit

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.OutingModeSwitch
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.designsystem.format.distanceText
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.domain.outing.OutingModeCheck
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.ValueOrigin
import org.pawtrace.core.domain.subject.SubjectSetting
import org.pawtrace.feature.subjects.R
import kotlin.time.Duration.Companion.seconds
import org.pawtrace.core.designsystem.R as DesignR

/** What the animal inherits and what is only for it (RF-ANI-03). */
@Composable
internal fun SettingsSection(
    form: EditSubjectUiState.Form,
    actions: EditSubjectActions,
) = Column {
    Column(Modifier.padding(horizontal = Spacing.Medium)) {
        SectionTitle(R.string.settings)
        Text(stringResource(R.string.settings_help))
    }
    val units = form.global[Defaults.UI_UNITS]
    SubjectSetting.entries.forEach { own ->
        val (value, origin) = form.settings[own]
        val source = if (origin == ValueOrigin.ANIMAL) R.string.origin_animal else R.string.origin_global
        ListItem(
            onClick = { actions.openDialog(EditSubjectDialog.ChangeSetting(own)) },
            supportingContent = {
                Text(stringResource(R.string.setting_value, own.format(value, units), stringResource(source)))
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) { Text(stringResource(own.label)) }
    }
    val interval = form.global[Defaults.CMD_OUTING_MODE_INTERVAL_SEC].seconds
    OutingModeSwitch(OutingModeCheck(form.settings.outingModeEnabled.value, interval)) {
        actions.onEvent(EditSubjectUiEvent.OutingModeSwitched(it))
    }
}

@get:StringRes
internal val SubjectSetting.label: Int
    get() =
        when (this) {
            SubjectSetting.EXPECTED_INTERVAL -> R.string.expected_interval
            SubjectSetting.STALE_AFTER -> R.string.stale_after
            SubjectSetting.LOST_AFTER -> R.string.lost_after
            SubjectSetting.LEASH_DISTANCE -> R.string.leash_distance
            SubjectSetting.LOW_BATTERY -> R.string.low_battery
        }

/** What it is for, in plain words. */
@get:StringRes
internal val SubjectSetting.help: Int
    get() =
        when (this) {
            SubjectSetting.EXPECTED_INTERVAL -> R.string.expected_interval_help
            SubjectSetting.STALE_AFTER -> R.string.stale_after_help
            SubjectSetting.LOST_AFTER -> R.string.lost_after_help
            SubjectSetting.LEASH_DISTANCE -> R.string.leash_distance_help
            SubjectSetting.LOW_BATTERY -> R.string.low_battery_help
        }

/** A value with its unit. */
@Composable
internal fun SubjectSetting.format(
    value: Int,
    units: Units,
): String =
    when (this) {
        SubjectSetting.EXPECTED_INTERVAL -> intervalText(value)
        SubjectSetting.STALE_AFTER, SubjectSetting.LOST_AFTER -> count(R.plurals.missed_positions, value)
        SubjectSetting.LEASH_DISTANCE -> distanceText(value.toDouble(), units)
        SubjectSetting.LOW_BATTERY -> stringResource(DesignR.string.battery_percent, value)
    }

@Composable
private fun intervalText(seconds: Int): String =
    if (seconds % SECONDS_PER_MINUTE == 0) {
        stringResource(R.string.minutes, seconds / SECONDS_PER_MINUTE)
    } else {
        stringResource(R.string.seconds, seconds)
    }

@Composable
private fun count(
    @PluralsRes text: Int,
    value: Int,
) = pluralStringResource(text, value, value)

private val SubjectSetting.measure: Measure
    get() =
        when (this) {
            SubjectSetting.EXPECTED_INTERVAL -> Measure.SECONDS
            SubjectSetting.STALE_AFTER, SubjectSetting.LOST_AFTER -> Measure.POSITIONS
            SubjectSetting.LEASH_DISTANCE -> Measure.DISTANCE
            SubjectSetting.LOW_BATTERY -> Measure.PERCENT
        }

internal fun SubjectSetting.input(units: Units) = NumberInput(measure, setting.range, units)

private const val SECONDS_PER_MINUTE = 60
