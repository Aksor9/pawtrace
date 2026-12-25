package org.pawtrace.feature.map

import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId

sealed interface MapUiEvent {
    /** In the list, or in a notification. */
    data class SubjectClicked(
        val id: SubjectId,
    ) : MapUiEvent

    data class MapTapped(
        val tap: MapTap,
    ) : MapUiEvent

    /** With the fingers. */
    data object MapMoved : MapUiEvent

    data class SortChosen(
        val sort: SubjectSort,
    ) : MapUiEvent

    data object CenterOnMeClicked : MapUiEvent

    /** The user looks at why their position is that of the node. */
    data object UserSourceClicked : MapUiEvent

    data object FitAllClicked : MapUiEvent

    data class FollowToggled(
        val id: SubjectId,
    ) : MapUiEvent

    data class LayerToggled(
        val layer: MapLayer,
        val isOn: Boolean,
    ) : MapUiEvent

    data object CardClosed : MapUiEvent

    data class SearchRequested(
        val request: SearchRequest,
    ) : MapUiEvent

    data object LocationDeclined : MapUiEvent

    /** The user answered the question of the system, whatever the answer. */
    data object PermissionAnswered : MapUiEvent

    data object RetryClicked : MapUiEvent
}

/** Things that happen once, and are not part of the state. */
sealed interface MapUiEffect {
    data class CenterOn(
        val position: LatLonE7,
    ) : MapUiEffect

    /** The followed animal moved: the zoom stays. */
    data class KeepOn(
        val position: LatLonE7,
    ) : MapUiEffect

    data class Fit(
        val positions: List<LatLonE7>,
    ) : MapUiEffect

    /** Tells apart the animals of a group. */
    data class Expand(
        val positions: List<LatLonE7>,
    ) : MapUiEffect

    data class OpenAnimal(
        val id: SubjectId,
    ) : MapUiEffect

    data object OpenList : MapUiEffect

    data object CloseList : MapUiEffect

    data object AskForLocation : MapUiEffect

    /** The location of the phone is off, and only the user can turn it on. */
    data object LocationIsOff : MapUiEffect

    /** It is on, but it has not found the user yet. */
    data object LocationIsUnknown : MapUiEffect

    data class ShowError(
        val error: AppError,
    ) : MapUiEffect
}
