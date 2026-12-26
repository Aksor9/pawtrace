package org.pawtrace.feature.map.measure

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.places.EditPlaceInputs
import javax.inject.Inject

/** Measures between two points of the map. The first one survives the death of the process. */
@HiltViewModel
class MeasureViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        inputs: EditPlaceInputs,
    ) : ViewModel() {
        private val from: Flow<LatLonE7?> =
            saved.getStateFlow<IntArray?>(FROM, null).map { it?.let { (lat, lon) -> LatLonE7(lat, lon) } }

        val state: StateFlow<MeasureUiState> =
            combine(from, inputs.around(null), flow { emit(inputs.lastPlaces()) }) { from, around, lastPlaces ->
                MeasureUiState(from, listOfNotNull(from ?: around.user).ifEmpty { lastPlaces }, around)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), MeasureUiState())

        fun measureFrom(place: LatLonE7) {
            saved[FROM] = intArrayOf(place.latE7, place.lonE7)
        }

        private companion object {
            const val FROM = "from"
            const val STOP_MS = 5_000L
        }
    }
