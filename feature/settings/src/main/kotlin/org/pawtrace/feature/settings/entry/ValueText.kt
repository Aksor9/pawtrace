package org.pawtrace.feature.settings.entry

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.format.measureText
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

/** What a setting is worth, for people. The [text] is how the app stores it. */
@Composable
internal fun SettingEntry.valueText(
    text: String,
    units: Units,
): String =
    when (setting) {
        is IntSetting -> measureText(measure, text.toInt(), units)
        is DecimalSetting -> measureText(measure, text.toDouble(), units)
        is ToggleSetting -> stringResource(if (text.toBoolean()) R.string.option_yes else R.string.option_no)
        is ChoiceSetting<*> -> optionText(setting.options.first { it.name == text })
        is FlagsSetting<*> -> flagsText(setting.chosenIn(text))
        is IdSetting -> DemoScenarios[text]?.let { stringResource(it) } ?: text
        is LanguageSetting -> languageText(text)
        is UrlSetting -> text
        is MemoSetting -> text
    }

/** In the order of the setting. */
internal fun FlagsSetting<*>.chosenIn(text: String): List<Enum<*>> {
    val names = text.split(',')
    return options.filter { it.name in names }
}

@Composable
private fun flagsText(flags: List<Enum<*>>): String {
    if (flags.isEmpty()) return stringResource(R.string.settings_no_option)
    return flags.map { optionText(it) }.joinToString().replaceFirstChar(Char::titlecase)
}
