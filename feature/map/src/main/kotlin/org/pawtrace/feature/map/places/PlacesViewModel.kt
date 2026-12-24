package org.pawtrace.feature.map.places

import androidx.compose.runtime.Immutable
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
import org.pawtrace.core.domain.place.PlaceKeeper
import org.pawtrace.core.domain.repository.PlaceRepository
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.UserMarker
import javax.inject.Inject

/** What the user has drawn on the map (RF-ALR-05, RF-MAP-11). */
@Immutable
data class PlacesUiState(
    /** `null` while nobody knows them. */
    val zones: List<Geofence>? = null,
    val markers: List<UserMarker> = emptyList(),
    val units: Units = Units.METRIC,
    val import: ZoneImport = ZoneImport.None,
)

/** How the last import of a file went. */
sealed interface ZoneImport {
    data object None : ZoneImport

    data object Running : ZoneImport

    data class Done(
        val count: Int,
    ) : ZoneImport

    data class Failed(
        val error: AppError,
    ) : ZoneImport
}

@HiltViewModel
class PlacesViewModel
    @Inject
    constructor(
        private val keeper: PlaceKeeper,
        places: PlaceRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        private val import = MutableStateFlow<ZoneImport>(ZoneImport.None)

        val state: StateFlow<PlacesUiState> =
            combine(places.geofences, places.markers, settings.settings, import) { zones, markers, settings, import ->
                PlacesUiState(zones, markers, settings[Defaults.UI_UNITS], import)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, PlacesUiState())

        /**
         * One file at a time.
         *
         * @param nameless what to call the zones that have no name in the file.
         */
        fun onFilePicked(
            address: String,
            nameless: String,
        ) {
            if (import.value == ZoneImport.Running) return
            import.value = ZoneImport.Running
            viewModelScope.launch {
                import.value =
                    when (val result = keeper.import(address, nameless)) {
                        is AppResult.Ok -> ZoneImport.Done(result.value)
                        is AppResult.Err -> ZoneImport.Failed(result.error)
                    }
            }
        }
    }
