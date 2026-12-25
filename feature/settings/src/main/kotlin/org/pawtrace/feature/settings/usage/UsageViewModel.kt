package org.pawtrace.feature.settings.usage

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
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.UsageProfile
import org.pawtrace.core.domain.settings.UsageProfiles
import javax.inject.Inject

/** Adjusts the app for a kind of use, after showing what changes, and can undo it (RF-CFG-07). */
@HiltViewModel
class UsageViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val wanted = MutableStateFlow<UsageProfile?>(null)
        private val error = MutableStateFlow<AppError?>(null)

        val state: StateFlow<UsageUiState> =
            combine(settings.settings, wanted, error, AppSettings::usage)
                .stateIn(viewModelScope, SharingStarted.Eagerly, UsageUiState.Loading)

        fun onEvent(event: UsageUiEvent) {
            when (event) {
                is UsageUiEvent.Looked -> {
                    wanted.value = event.profile
                    error.value = null
                }

                is UsageUiEvent.Chosen -> {
                    val profile = wanted.value ?: return
                    change { UsageProfiles.choose(profile, it) }
                }

                is UsageUiEvent.Undone -> {
                    change(UsageProfiles::undo)
                }
            }
        }

        private fun change(change: (AppSettings) -> AppSettings) {
            viewModelScope.launch {
                val result = settings.update(change)
                error.value = (result as? AppResult.Err)?.error
                if (result is AppResult.Ok) wanted.value = null
            }
        }
    }
