package org.pawtrace.feature.subjects.species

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
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Species
import org.pawtrace.core.model.SpeciesId
import javax.inject.Inject

@Immutable
data class SpeciesUiState(
    val isLoading: Boolean = true,
    val species: List<Species> = emptyList(),
    /** For the species that do not have one of their own. */
    val globalMaxSpeedKmh: Int = 0,
    val error: AppError? = null,
)

sealed interface SpeciesUiEvent {
    /** New or changed. */
    data class Saved(
        val species: Species,
    ) : SpeciesUiEvent

    data class Deleted(
        val id: SpeciesId,
    ) : SpeciesUiEvent
}

/** The catalogue of species, which the user can change (RF-ANI-01). */
@HiltViewModel
class SpeciesViewModel
    @Inject
    constructor(
        private val subjects: SubjectRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        private val error = MutableStateFlow<AppError?>(null)

        val state: StateFlow<SpeciesUiState> =
            combine(subjects.species, settings.settings, error) { species, global, error ->
                SpeciesUiState(isLoading = false, species, global[Defaults.STATS_MAX_SPEED_KMH], error)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, SpeciesUiState())

        fun onEvent(event: SpeciesUiEvent) {
            viewModelScope.launch {
                val result =
                    when (event) {
                        is SpeciesUiEvent.Saved -> subjects.saveSpecies(event.species)
                        is SpeciesUiEvent.Deleted -> subjects.deleteSpecies(event.id)
                    }
                error.value = (result as? AppResult.Err)?.error
            }
        }
    }
