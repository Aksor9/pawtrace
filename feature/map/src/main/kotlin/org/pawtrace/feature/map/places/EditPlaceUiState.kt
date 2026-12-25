package org.pawtrace.feature.map.places

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.place.PlaceDraft
import org.pawtrace.core.domain.place.ZoneKind
import org.pawtrace.core.domain.place.ZoneProblem
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.UserMarker

enum class PlaceKind { ZONE, MARKER }

/** The form of a zone or of a marker. */
sealed interface EditPlaceUiState {
    data object Loading : EditPlaceUiState

    @Immutable
    data class Form(
        val draft: PlaceDraft,
        val isNew: Boolean = true,
        /** There is something that would be lost by leaving, besides where the map looks. */
        val isChanged: Boolean = false,
        /** Some alert needs it, so it can not be deleted. */
        val isUsed: Boolean = false,
        /** Where it was, or where to look for a new one. Empty if nobody knows. */
        val start: List<LatLonE7> = emptyList(),
        /** The polygon as it is now, if there is one. */
        val polygon: Geofence.Shape.Polygon? = null,
        /** What is wrong, once the user has tried to save. */
        val problem: ZoneProblem? = null,
        val error: AppError? = null,
        val around: Around = Around(),
    ) : EditPlaceUiState
}

/** What helps to know where the map looks. */
@Immutable
data class Around(
    /** The others. */
    val zones: List<Geofence> = emptyList(),
    val markers: List<UserMarker> = emptyList(),
    /** `null` if nobody knows it now. */
    val user: LatLonE7? = null,
    val maps: List<OfflineRegion> = emptyList(),
    val units: Units = Units.METRIC,
)

sealed interface EditPlaceUiEvent {
    /** Something that the user writes or chooses. */
    sealed interface Change : EditPlaceUiEvent

    data class NameChanged(
        val name: String,
    ) : Change

    /** Only of a marker. */
    data class IconChosen(
        val key: String,
    ) : Change

    /** The rest are only of a zone. */
    data class KindChosen(
        val kind: ZoneKind,
    ) : Change

    data class RadiusChanged(
        val radiusM: Int,
    ) : Change

    data class CornerAdded(
        val position: LatLonE7,
    ) : Change

    data object CornerRemoved : Change

    /**
     * @property center of the map, or `null` if the user has not moved it.
     * @property proposal the name, if the user has written none.
     */
    data class SaveClicked(
        val center: LatLonE7?,
        val proposal: String,
    ) : EditPlaceUiEvent

    data object DeleteConfirmed : EditPlaceUiEvent

    /** What failed, once more. */
    data object Retried : EditPlaceUiEvent
}

sealed interface EditPlaceUiEffect {
    /** There is nothing else to do here. */
    data object Close : EditPlaceUiEffect
}
