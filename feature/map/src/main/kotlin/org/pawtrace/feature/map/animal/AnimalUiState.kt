package org.pawtrace.feature.map.animal

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.CoordinateFormat
import org.pawtrace.core.domain.settings.Units
import kotlin.time.Duration

sealed interface AnimalUiState {
    data object Loading : AnimalUiState

    @Immutable
    data class Content(
        val sight: AnimalSight,
        val units: Units = Units.METRIC,
        val coordinates: CoordinateFormat = CoordinateFormat.DECIMAL,
        /** How far back the track goes. */
        val trackDuration: Duration = Duration.ZERO,
        /** What the search costs, until the user answers. */
        val question: SearchQuestion? = null,
        val problem: AnimalProblem? = null,
    ) : AnimalUiState
}

/** What the user asked for and the app could not do. */
data class AnimalProblem(
    val error: AppError,
    val request: AnimalUiEvent,
)

sealed interface AnimalUiEvent {
    data object PositionRequested : AnimalUiEvent

    data object RingRequested : AnimalUiEvent

    data class SearchRequested(
        val request: SearchRequest,
    ) : AnimalUiEvent
}

sealed interface AnimalUiEffect {
    /** The animal does not exist any more, or it is archived. */
    data object Close : AnimalUiEffect
}
