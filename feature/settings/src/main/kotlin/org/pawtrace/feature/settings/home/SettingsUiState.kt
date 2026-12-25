package org.pawtrace.feature.settings.home

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.feature.settings.entry.SettingsSection

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    @Immutable
    data class Content(
        val sections: List<SettingsSection>,
        val isAdvanced: Boolean = false,
        val usage: UsageProfile = UsageProfile.CUSTOM,
        /** The switch could not be stored. */
        val error: AppError? = null,
    ) : SettingsUiState
}

sealed interface SettingsUiEvent {
    data class AdvancedSwitched(
        val isAdvanced: Boolean,
    ) : SettingsUiEvent
}
