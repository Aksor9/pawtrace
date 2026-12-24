package org.pawtrace.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import javax.inject.Inject

data class WelcomeUiState(
    /** The user has decided, and the app is opening the map. */
    val isStarting: Boolean = false,
    val error: AppError? = null,
)

/** The user only decides which animals to see. The app leaves this screen when that is stored. */
@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val current = MutableStateFlow(WelcomeUiState())

        val state: StateFlow<WelcomeUiState> = current.asStateFlow()

        fun onSourceChosen(source: AnimalSource) {
            if (current.value.isStarting) return
            current.value = WelcomeUiState(isStarting = true)
            viewModelScope.launch {
                val result = settings.set(Defaults.DEMO_ANIMAL_SOURCE, source)
                // Also without an error: this lives as long as the app, and the user comes back when the demo ends.
                current.value = WelcomeUiState(error = (result as? AppResult.Err)?.error)
            }
        }
    }
