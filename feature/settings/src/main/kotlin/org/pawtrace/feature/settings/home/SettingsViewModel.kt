package org.pawtrace.feature.settings.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.entry.SettingsSection
import javax.inject.Inject

/** The menu of the settings (RF-CFG-01). */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val error = MutableStateFlow<AppError?>(null)

        val state: StateFlow<SettingsUiState> =
            combine(settings.settings, error) { settings, error ->
                val isAdvanced = settings[Defaults.UI_ADVANCED_SETTINGS]
                val sections = SettingsSection.entries.filter { it.entries(isAdvanced).isNotEmpty() }
                SettingsUiState.Content(sections, isAdvanced, settings[Defaults.UI_USAGE_PROFILE], error)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, SettingsUiState.Loading)

        fun onEvent(event: SettingsUiEvent) {
            when (event) {
                is SettingsUiEvent.AdvancedSwitched -> {
                    viewModelScope.launch {
                        val result = settings.set(Defaults.UI_ADVANCED_SETTINGS, event.isAdvanced)
                        error.value = (result as? AppResult.Err)?.error
                    }
                }
            }
        }
    }
