package org.pawtrace.core.mapui.content

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId

/** What goes over the base map. */
@Immutable
data class MapContent(
    val subjects: List<SubjectMarker> = emptyList(),
    val tracks: List<TrackLine> = emptyList(),
    val user: UserMarker? = null,
    val zones: List<ZoneArea> = emptyList(),
    val places: List<PlaceMarker> = emptyList(),
    val nodes: List<NodeMarker> = emptyList(),
    /** Of the zone that the user is drawing, in order. They are joined from the second one on. */
    val corners: List<LatLonE7> = emptyList(),
    val cursor: RouteCursor? = null,
    val dots: List<SignalDot> = emptyList(),
)

/** A zone of the user (RF-ALR-05). */
@Immutable
data class ZoneArea(
    val name: String,
    val shape: Geofence.Shape,
)

/** Something that the user marked, such as the car (RF-MAP-11). */
@Immutable
data class PlaceMarker(
    val name: String,
    /** One of the `PlaceIcons`. */
    val iconKey: String,
    val position: LatLonE7,
)

/** A node that no animal wears. */
@Immutable
data class NodeMarker(
    val name: String,
    val position: LatLonE7,
    /** Always there: a position without its age misleads (P3). */
    val age: String,
)

/** An animal with a position. Those without one are only in the lists (SDD §11.2). */
@Immutable
data class SubjectMarker(
    val id: SubjectId,
    val name: String,
    val iconKey: String,
    val color: Color,
    val position: LatLonE7,
    val freshness: Freshness,
    /** Always there: a position without its age misleads (P3). */
    val age: String,
    /** Radius of the error, or `null` if nobody knows it. */
    val uncertaintyM: Double? = null,
    /** It is never hidden in a group with others. */
    val isSelected: Boolean = false,
)

/** Where an animal has been, oldest first. */
@Immutable
data class TrackLine(
    val color: Color,
    val points: List<LatLonE7>,
    /** Nobody knows the way from one point to the next one (RF-EST-03). */
    val isGap: Boolean = false,
    /** Whose it is, for a map with several and without the animals. The colour alone does not say it. */
    val name: String? = null,
)

/** The place of a track that the user is looking at. */
@Immutable
data class RouteCursor(
    val color: Color,
    val position: LatLonE7,
)

/** A place with something that was heard. The stronger the signal, the larger the dot. */
@Immutable
data class SignalDot(
    val color: Color,
    val position: LatLonE7,
    /** From 0 to 1. */
    val level: Float,
) {
    companion object {
        /** On the map and in its legend. */
        val WEAK_RADIUS = 3.dp
        val STRONG_RADIUS = 8.dp
        val RING = 1.dp
    }
}

@Immutable
data class UserMarker(
    val position: LatLonE7,
    val accuracyM: Double? = null,
    /** Clockwise from the true north, or `null` if the compass can not be trusted. */
    val headingDeg: Double? = null,
)

/** Something that the user touched on the map. */
sealed interface MapTap {
    data class OnSubject(
        val id: SubjectId,
    ) : MapTap

    /** Several animals that are too close to be told apart at this zoom. */
    data class OnGroup(
        val ids: List<SubjectId>,
    ) : MapTap

    /** There is only the map there. */
    data class OnGround(
        val position: LatLonE7,
    ) : MapTap
}
