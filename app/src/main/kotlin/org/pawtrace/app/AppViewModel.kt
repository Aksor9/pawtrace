package org.pawtrace.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.pawtrace.feature.map.MapRequest
import javax.inject.Inject

data class AppUiState(
    val stage: Stage = Stage.Loading,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** What the notification that the user touched wants from the map, until it is done. */
    val mapRequest: MapRequest? = null,
)

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        worlds: Worlds,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val mapRequest = MutableStateFlow<MapRequest?>(null)

        val state: StateFlow<AppUiState> =
            combine(worlds.stage, settings.settings, mapRequest) { stage, settings, request ->
                AppUiState(stage, settings[Defaults.UI_THEME], request)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, AppUiState())

        fun onMapRequest(request: MapRequest) {
            mapRequest.value = request
        }

        fun onMapRequestDone() {
            mapRequest.value = null
        }

        /** Back to the welcome screen. If it cannot be stored, the banner is still there to try again. */
        fun onLeaveDemo() {
            viewModelScope.launch { settings.set(Defaults.DEMO_ANIMAL_SOURCE, AnimalSource.UNDECIDED) }
        }
    }
