package org.pawtrace.feature.navigate

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.search.AnimalSight
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.settings.Units

sealed interface NavigateUiState {
    data object Loading : NavigateUiState

    @Immutable
    data class Content(
        val sight: AnimalSight,
        val units: Units = Units.METRIC,
        /** The user has said that the animal is there. */
        val isFound: Boolean = false,
        /** What the search costs, until the user answers. */
        val question: SearchQuestion? = null,
        val problem: NavigateProblem? = null,
    ) : NavigateUiState
}

/** What the user asked for and the app could not do. */
data class NavigateProblem(
    val error: AppError,
    val request: NavigateUiEvent,
)

sealed interface NavigateUiEvent {
    data object PositionRequested : NavigateUiEvent

    data object RingRequested : NavigateUiEvent

    data class SearchRequested(
        val request: SearchRequest,
    ) : NavigateUiEvent

    data object Found : NavigateUiEvent
}

sealed interface NavigateUiEffect {
    /** The animal does not exist any more, or it is archived. */
    data object Close : NavigateUiEffect
}
