package org.pawtrace.feature.settings.usage

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import org.pawtrace.feature.settings.entry.SettingEntry
import org.pawtrace.feature.settings.entry.SettingsSection

sealed interface UsageUiState {
    data object Loading : UsageUiState

    @Immutable
    data class Content(
        val current: UsageProfile,
        val canUndo: Boolean = false,
        /** The one that the user looks at, or `null` if it is the current one. */
        val preview: UsagePreview? = null,
        val units: Units = Units.METRIC,
        val error: AppError? = null,
    ) : UsageUiState
}

/** What a profile would change. */
@Immutable
@ConsistentCopyVisibility
data class UsagePreview internal constructor(
    val profile: UsageProfile,
    internal val changes: List<SettingChange>,
) {
    /** Those that already work do not change alone. */
    val changesNewCollars: Boolean get() =
        changes.any {
            it.entry.setting.key
                .startsWith(TEMPLATE)
        }

    /** It costs battery and radio, so the user has to know it before. */
    val turnsOnOutingMode: Boolean
        get() = changes.any { it.entry.setting == Defaults.CMD_OUTING_MODE_ENABLED && it.after.toBoolean() }

    private companion object {
        const val TEMPLATE = "tpl."
    }
}

/** A setting before and after, as the app stores it. */
internal data class SettingChange(
    val entry: SettingEntry,
    val before: String,
    val after: String,
)

internal fun AppSettings.previewOf(profile: UsageProfile): UsagePreview {
    val after = UsageProfiles.choose(profile, this)
    val changes =
        SettingsSection.entries
            .flatMap { it.entries(isAdvanced = true) }
            .filter { it.setting in UsageProfiles.settings && this[it.setting] != after[it.setting] }
            .map { SettingChange(it, textOf(it.setting), after.textOf(it.setting)) }
    return UsagePreview(profile, changes)
}

internal fun AppSettings.usage(
    wanted: UsageProfile?,
    error: AppError?,
): UsageUiState.Content {
    val current = this[Defaults.UI_USAGE_PROFILE]
    val preview = wanted?.takeIf { it != current }?.let(::previewOf)
    return UsageUiState.Content(current, UsageProfiles.canUndo(this), preview, this[Defaults.UI_UNITS], error)
}

sealed interface UsageUiEvent {
    /** To see what it changes. */
    data class Looked(
        val profile: UsageProfile,
    ) : UsageUiEvent

    /** The user wants the one that they look at. */
    data object Chosen : UsageUiEvent

    data object Undone : UsageUiEvent
}
