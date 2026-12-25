package org.pawtrace.feature.settings.section

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.ChoiceSetting
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.feature.settings.entry.SettingEntry
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.settings.entry.offered

sealed interface SectionUiState {
    val section: SettingsSection

    data class Loading(
        override val section: SettingsSection,
    ) : SectionUiState

    @Immutable
    data class Content(
        override val section: SettingsSection,
        val rows: List<SettingRow>,
        val units: Units = Units.METRIC,
        val problem: SettingProblem? = null,
    ) : SectionUiState
}

/** A setting with its values, as the app stores them. */
@ConsistentCopyVisibility
data class SettingRow internal constructor(
    internal val entry: SettingEntry,
    val text: String,
    val default: String,
) {
    val isChanged: Boolean get() = text != default

    /** "Not decided yet" is where the app starts, and nobody can choose it. */
    internal val hasUsualValue: Boolean
        get() = (entry.setting as? ChoiceSetting<*>)?.offered?.any { it.name == default } ?: true
}

internal fun AppSettings.rowOf(entry: SettingEntry) =
    SettingRow(entry, textOf(entry.setting), AppSettings.DEFAULT.textOf(entry.setting))

/** What could not be stored, to try it again. */
data class SettingProblem(
    val error: AppError,
    val request: SectionUiEvent,
)

sealed interface SectionUiEvent {
    /** @property text as the app stores it. */
    data class Changed(
        val setting: Setting<*>,
        val text: String,
    ) : SectionUiEvent
}
