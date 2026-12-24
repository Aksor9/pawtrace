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
    /** What the user asks to store. */
    sealed interface Change : SpeciesUiEvent

    /** New or changed. */
    data class Saved(
        val species: Species,
    ) : Change

    data class Deleted(
        val id: SpeciesId,
    ) : Change

    /** The change that failed, once more. */
    data object Retried : SpeciesUiEvent
}

/** The catalogue of species, which the user can change (RF-ANI-01). */
@HiltViewModel
class SpeciesViewModel
    @Inject
    constructor(
        private val subjects: SubjectRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        private class Failure(
            val change: SpeciesUiEvent.Change,
            val error: AppError,
        )

        private val failure = MutableStateFlow<Failure?>(null)

        val state: StateFlow<SpeciesUiState> =
            combine(subjects.species, settings.settings, failure) { species, global, failure ->
                SpeciesUiState(isLoading = false, species, global[Defaults.STATS_MAX_SPEED_KMH], failure?.error)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, SpeciesUiState())

        fun onEvent(event: SpeciesUiEvent) {
            val change = event as? SpeciesUiEvent.Change ?: failure.value?.change ?: return
            viewModelScope.launch {
                val result =
                    when (change) {
                        is SpeciesUiEvent.Saved -> subjects.saveSpecies(change.species)
                        is SpeciesUiEvent.Deleted -> subjects.deleteSpecies(change.id)
                    }
                failure.value = (result as? AppResult.Err)?.let { Failure(change, it.error) }
            }
        }
    }
