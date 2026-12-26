package org.pawtrace.feature.settings.section

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import org.pawtrace.core.designsystem.component.CheckRow
import org.pawtrace.core.designsystem.component.ChoiceRow
import org.pawtrace.core.designsystem.format.appLanguages
import org.pawtrace.core.designsystem.theme.Spacing
import org.pawtrace.core.designsystem.theme.TouchTarget
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.DecimalSetting
import org.pawtrace.core.domain.settings.FlagsSetting
import org.pawtrace.core.domain.settings.IdSetting
import org.pawtrace.core.domain.settings.IntSetting
import org.pawtrace.core.domain.settings.LanguageSetting
import org.pawtrace.core.domain.settings.MemoSetting
import org.pawtrace.core.domain.settings.ToggleSetting
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.UrlSetting
import org.pawtrace.feature.settings.R
import org.pawtrace.feature.settings.entry.DecimalInput
import org.pawtrace.feature.settings.entry.DemoScenarios
import org.pawtrace.feature.settings.entry.ValueInput
import org.pawtrace.feature.settings.entry.WholeInput
import org.pawtrace.feature.settings.entry.chosenIn
import org.pawtrace.feature.settings.entry.languageText
import org.pawtrace.feature.settings.entry.offered
import org.pawtrace.feature.settings.entry.optionText
import org.pawtrace.feature.settings.entry.valueText

/**
 * Changes one setting.
 *
 * @param onSave with the value as the app stores it.
 */
@Composable
internal fun Editor(
    row: SettingRow,
    units: Units,
    onClose: () -> Unit,
    onSave: (String) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val entry = row.entry
    val dialog = EditorDialog(row, units, onClose, onSave)
    when (val setting = entry.setting) {
        is ChoiceSetting<*> -> {
            val options = setting.offered.map { it.name to optionText(it) }
            dialog.Choice(options)
        }

        is IdSetting -> {
            dialog.Choice(DemoScenarios.map { (id, title) -> id to stringResource(title) })
        }

        is LanguageSetting -> {
            val tags = listOf(setting.default) + LocalResources.current.appLanguages()
            dialog.Choice(tags.map { it to languageText(it) })
        }

        is FlagsSetting<*> -> {
            dialog.Flags(setting)
        }

        is IntSetting -> {
            dialog.Number(remember(setting, units) { WholeInput(setting, entry.measure, units) })
        }

        is DecimalSetting -> {
            dialog.Number(remember(setting, locale) { DecimalInput(setting, entry.measure, locale) })
        }

        is UrlSetting -> {
            dialog.Address(setting)
        }

        // Its own row changes it.
        is ToggleSetting -> {}

        // It is in no section.
        is MemoSetting -> {}
    }
}

/** What all of them have: its name, how to go back to the usual value, and how to leave. */
private class EditorDialog(
    private val row: SettingRow,
    private val units: Units,
    private val onClose: () -> Unit,
    private val onSave: (String) -> Unit,
) {
    /** One is enough, so there is nothing to save. */
    @Composable
    fun Choice(options: List<Pair<String, String>>) =
        Frame {
            Column(Modifier.selectableGroup()) {
                options.forEach { (option, title) ->
                    ChoiceRow(title, isChosen = option == row.text) { onSave(option) }
                }
            }
        }

    @Composable
    fun Flags(setting: FlagsSetting<*>) {
        var text by rememberSaveable { mutableStateOf(row.text) }
        Frame(text) {
            val chosen = setting.chosenIn(text)
            setting.options.forEach { option ->
                val title = optionText(option).replaceFirstChar(Char::titlecase)
                CheckRow(title, isChecked = option in chosen) { isChosen ->
                    val names = if (isChosen) chosen + option else chosen - option
                    text = setting.options.filter { it in names }.joinToString(",") { it.name }
                }
            }
        }
    }

    @Composable
    fun Number(input: ValueInput) {
        var written by rememberSaveable { mutableStateOf(input.write(row.text)) }
        val value = input.read(written)
        Frame(value) {
            Field(
                written,
                stringResource(input.label),
                stringResource(R.string.settings_range, input.first, input.last),
                isWrong = value == null,
                KeyboardType.Decimal,
            ) { written = it }
        }
    }

    @Composable
    fun Address(setting: UrlSetting) {
        var written by rememberSaveable { mutableStateOf(row.text) }
        val value = setting.decode(written.trim())
        val help = stringResource(R.string.settings_address)
        Frame(value) {
            Field(written, stringResource(row.entry.title), help, value == null, KeyboardType.Uri) { written = it }
        }
    }

    /** @param value what to save, or `null` while it is not valid. */
    @Composable
    private fun Frame(
        value: String?,
        content: @Composable ColumnScope.() -> Unit,
    ) = Frame(
        save = {
            Button(R.string.settings_save, isEnabled = value != null) { if (value != null) onSave(value) }
        },
        content,
    )

    @Composable
    private fun Frame(
        save: (@Composable () -> Unit)? = null,
        content: @Composable ColumnScope.() -> Unit,
    ) = AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(row.entry.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.Small)) {
                row.entry.help?.let { Text(stringResource(it)) }
                content()
                Default()
            }
        },
        confirmButton = { save?.invoke() ?: Button(R.string.settings_close, onClick = onClose) },
        dismissButton = save?.let { { Button(R.string.settings_close, onClick = onClose) } },
    )

    @Composable
    private fun Default() {
        if (!row.hasUsualValue) return
        val default = row.entry.valueText(row.default, units)
        if (row.isChanged) {
            TextButton({ onSave(row.default) }, Modifier.heightIn(min = TouchTarget.Minimum)) {
                Text(stringResource(R.string.settings_use_default, default))
            }
        } else {
            Text(stringResource(R.string.settings_changed, default))
        }
    }
}

@Composable
private fun Field(
    written: String,
    label: String,
    help: String,
    isWrong: Boolean,
    keyboard: KeyboardType,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    written,
    onChange,
    Modifier.fillMaxWidth(),
    label = { Text(label) },
    supportingText = { Text(help) },
    isError = isWrong,
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard),
)

@Composable
private fun Button(
    text: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) = TextButton(onClick, Modifier.heightIn(min = TouchTarget.Minimum), isEnabled) { Text(stringResource(text)) }
