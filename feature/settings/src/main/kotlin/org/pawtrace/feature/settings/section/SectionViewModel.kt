package org.pawtrace.feature.settings.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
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
import org.pawtrace.core.domain.settings.Setting
import org.pawtrace.feature.settings.entry.SettingsSection

/** Some of the settings, with what each one is worth and what it was worth at first (RF-CFG-01). */
@HiltViewModel(assistedFactory = SectionViewModel.Factory::class)
class SectionViewModel
    @AssistedInject
    constructor(
        @Assisted private val section: SettingsSection,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(section: SettingsSection): SectionViewModel
        }

        private val problem = MutableStateFlow<SettingProblem?>(null)

        val state: StateFlow<SectionUiState> =
            combine(settings.settings, problem) { settings, problem ->
                val entries = section.entries(settings[Defaults.UI_ADVANCED_SETTINGS])
                SectionUiState.Content(section, entries.map(settings::rowOf), settings[Defaults.UI_UNITS], problem)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, SectionUiState.Loading(section))

        fun onEvent(event: SectionUiEvent) {
            when (event) {
                is SectionUiEvent.Changed -> {
                    viewModelScope.launch {
                        val result = change(event.setting, event.text)
                        problem.value = (result as? AppResult.Err)?.let { SettingProblem(it.error, event) }
                    }
                }
            }
        }

        /** Who chooses the usual value also wants that of the next versions of the app. */
        private suspend fun <T : Any> change(
            setting: Setting<T>,
            text: String,
        ): AppResult<Unit> {
            val value = setting.decode(text) ?: return AppResult.Err(AppError.InvalidInput(setting.key))
            return if (value == setting.default) settings.reset(setting) else settings.set(setting, value)
        }
    }
