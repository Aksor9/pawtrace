package org.pawtrace.feature.map

import androidx.compose.runtime.Immutable
import org.pawtrace.core.common.AppError
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.map.MapLayer
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.search.SearchQuestion
import org.pawtrace.core.domain.settings.Hand
import org.pawtrace.core.domain.settings.Units
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.OfflineRegion
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.UserMarker
import kotlin.time.Duration

@Immutable
data class MapUiState(
    val subjects: SubjectsState = SubjectsState.Loading,
    val tracks: Map<SubjectId, List<LatLonE7>> = emptyMap(),
    /** `null` if nobody knows it now. */
    val user: UserPlace? = null,
    val availability: LocationAvailability = LocationAvailability.AVAILABLE,
    val gateway: GatewayStatus = GatewayStatus(ConnectionState.Idle),
    /** Of the active outing. */
    val outingDuration: Duration? = null,
    val choices: MapChoices = MapChoices(),
    /** What the user wants on the map. The rest of the state has only that. */
    val layers: Set<MapLayer> = MapLayer.entries.toSet(),
    /** The offline ones, also those that are not here yet. */
    val maps: List<OfflineRegion> = emptyList(),
    val zones: List<Geofence> = emptyList(),
    val markers: List<UserMarker> = emptyList(),
    val nodes: List<SeenNode> = emptyList(),
    /** A virtual leash should be watching, and it has nowhere to measure from (SDD §13.5). */
    val isLeashInactive: Boolean = false,
    /** What a search costs, until the user answers. */
    val question: SearchQuestion? = null,
    val units: Units = Units.METRIC,
    val hand: Hand = Hand.RIGHT,
    /** The user wants to see it without touching the phone (RF-CFG-06). */
    val keepsScreenOn: Boolean = false,
) {
    val items: List<SubjectItem>
        get() = (subjects as? SubjectsState.Ready)?.items.orEmpty()

    val selected: SubjectItem?
        get() = items.find { it.id == choices.selected }

    /** Why the app wants the location, before the question of the system (SDD §15.1), and only when it is useful. */
    val explainsLocation: Boolean
        get() = items.isNotEmpty() && availability == LocationAvailability.NO_PERMISSION && !choices.isLocationDeclined

    val canStartOuting: Boolean get() = items.isNotEmpty() && outingDuration == null

    /** Until the last search ends, or `null` if there is none. */
    val searchLeft: Duration? get() = items.mapNotNull { it.status.searchLeft }.maxOrNull()

    /** There is some collar that is not in search mode. */
    val canSearch: Boolean get() = items.any { it.status.tracker != null && it.status.searchLeft == null }

    /** Something covers the lower part of the map. */
    val hasCard: Boolean get() = selected != null || explainsLocation
}

/** A node that no animal wears. */
@Immutable
data class SeenNode(
    val name: String,
    val position: LatLonE7,
    val age: Duration,
)

/** What the user chose on this screen. */
@Immutable
data class MapChoices(
    val sort: SubjectSort = SubjectSort.NEAREST,
    val selected: SubjectId? = null,
    val followed: SubjectId? = null,
    val isLocationDeclined: Boolean = false,
)

sealed interface SubjectsState {
    data object Loading : SubjectsState

    data class Failed(
        val error: AppError,
    ) : SubjectsState

    /** @property items in the order that the user chose. */
    @Immutable
    data class Ready(
        val items: List<SubjectItem>,
    ) : SubjectsState {
        val worst: SubjectItem?
            get() = items.minWithOrNull(compareBy(SubjectStatus.WORST_FIRST) { it.status })
    }
}

@Immutable
data class SubjectItem(
    val status: SubjectStatus,
    /** From the user. */
    val distanceM: Double? = null,
    /** From the user, clockwise from the true north. */
    val bearingDeg: Double? = null,
    /** In the outing in progress, at least. `null` until there is a way to measure. */
    val coveredM: Double? = null,
) {
    val id: SubjectId get() = status.subject.id
    val place: LatLonE7? get() = status.position?.fix?.position
}

enum class SubjectSort { NEAREST, OLDEST, NAME }
