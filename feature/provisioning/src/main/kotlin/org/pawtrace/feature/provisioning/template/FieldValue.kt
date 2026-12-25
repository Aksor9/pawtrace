package org.pawtrace.feature.provisioning.template

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.component.CheckRow
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.component.NumberField
import org.pawtrace.core.designsystem.component.OneOf
import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.designsystem.format.NumberInput
import org.pawtrace.core.designsystem.format.help
import org.pawtrace.core.designsystem.format.title
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.provisioning.NodeValue
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.FlagsSetting
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.domain.settings.ToggleSetting
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.feature.provisioning.R
import org.pawtrace.feature.provisioning.help
import org.pawtrace.feature.provisioning.template.EditTemplateUiEvent.ValueChanged
import org.pawtrace.feature.provisioning.text
import org.pawtrace.feature.provisioning.title
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.pawtrace.core.designsystem.R as DesignR

@Composable
internal fun FieldValue(
    field: NodeField,
    template: NodeTemplate,
    settings: AppSettings,
    onChange: (ValueChanged<*>) -> Unit,
) {
    when (field) {
        NodeField.ROLE -> RoleValue(template.role, settings, onChange)

        NodeField.POSITION_BROADCAST -> SecondsValue(template.positionBroadcast, settings, onChange)

        NodeField.GPS_UPDATE -> SecondsValue(template.gpsUpdate, settings, onChange)

        NodeField.SMART_BROADCAST -> template.smartBroadcast?.let { YesNoValue(it, settings, onChange) }

        NodeField.POSITION_FLAGS -> template.positionFlags?.let { FlagsValue(it, settings, onChange) }

        NodeField.DEVICE_TELEMETRY -> template.deviceTelemetry?.let { SecondsValue(it, settings, onChange) }

        NodeField.EXTERNAL_NOTIFICATION_BELL -> template.bell?.let { YesNoValue(it, settings, onChange) }

        // The others are not in the templates.
        else -> Unit
    }
}

@Composable
private fun YesNoValue(
    setting: ToggleSetting,
    settings: AppSettings,
    onChange: (ValueChanged<*>) -> Unit,
) = OneOf(
    listOf(true, false),
    settings[setting],
    { stringResource(if (it) R.string.value_yes else R.string.value_no) },
) { onChange(ValueChanged(setting, it)) }

@Composable
private fun FlagsValue(
    setting: FlagsSetting<PositionFlag>,
    settings: AppSettings,
    onChange: (ValueChanged<*>) -> Unit,
) = Column {
    val chosen = settings[setting]
    setting.options.forEach { flag ->
        CheckRow(stringResource(flag.title).replaceFirstChar(Char::titlecase), isChecked = flag in chosen) {
            onChange(ValueChanged(setting, if (it) chosen + flag else chosen - flag))
        }
    }
}

/** Always in seconds, as in the documentation of Meshtastic, with what they are in hours. */
@Composable
private fun SecondsValue(
    setting: IntSetting,
    settings: AppSettings,
    onChange: (ValueChanged<*>) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
    val input = NumberInput(Measure.SECONDS, setting.range, settings[Defaults.UI_UNITS])
    var text by rememberSaveable { mutableStateOf(input.write(settings[setting])) }
    NumberField(
        text,
        stringResource(input.unit),
        input.range,
        isWrong = input.read(text) == null,
        Modifier.fillMaxWidth(),
    ) { written ->
        text = written
        input.read(written)?.let { onChange(ValueChanged(setting, it)) }
    }
    // Nobody knows how long 43,200 seconds are.
    if (settings[setting].seconds >= 2.minutes) {
        Text(text(NodeValue.Interval(settings[setting])), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** They are too many to be always on the screen. */
@Composable
private fun RoleValue(
    setting: ChoiceSetting<NodeRole>,
    settings: AppSettings,
    onChange: (ValueChanged<*>) -> Unit,
) = Column {
    val chosen = settings[setting]
    var isChoosing by remember { mutableStateOf(false) }
    Text(stringResource(chosen.title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(chosen.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    TextButton({ isChoosing = true }, Modifier.heightIn(min = TouchTarget.Critical)) {
        Text(stringResource(R.string.template_choose_role), style = MaterialTheme.typography.titleMedium)
    }
    if (isChoosing) {
        RoleDialog(setting.options, chosen, onClose = { isChoosing = false }) { onChange(ValueChanged(setting, it)) }
    }
}

@Composable
private fun RoleDialog(
    options: List<NodeRole>,
    chosen: NodeRole,
    onClose: () -> Unit,
    onChoose: (NodeRole) -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(DesignR.string.field_role)) },
    text = {
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
            options.forEach { role ->
                ChoiceRow(stringResource(role.title), isChosen = role == chosen, stringResource(role.help)) {
                    onClose()
                    onChoose(role)
                }
            }
        }
    },
    confirmButton = {
        TextButton(onClose, Modifier.heightIn(min = TouchTarget.Minimum)) {
            Text(stringResource(R.string.template_close))
        }
    },
)
