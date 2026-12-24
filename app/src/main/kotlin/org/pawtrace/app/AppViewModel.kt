package org.pawtrace.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pawtrace.app.world.Stage
import org.pawtrace.app.world.Worlds
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.AnimalSource
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.ThemeMode
import javax.inject.Inject

data class AppUiState(
    val stage: Stage = Stage.Loading,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        worlds: Worlds,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        val state: StateFlow<AppUiState> =
            combine(
                worlds.stage,
                settings.settings,
            ) { stage, settings -> AppUiState(stage, settings[Defaults.UI_THEME]) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

        /** Back to the welcome screen. If it cannot be stored, the banner is still there to try again. */
        fun onLeaveDemo() {
            viewModelScope.launch { settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.UNDECIDED) }
        }
    }
