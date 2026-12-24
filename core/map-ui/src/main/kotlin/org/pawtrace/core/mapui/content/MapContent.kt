package org.pawtrace.core.mapui.content

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId

/** What moves over the base map. */
@Immutable
data class MapContent(
    val subjects: List<SubjectMarker> = emptyList(),
    val tracks: List<TrackLine> = emptyList(),
    val user: UserMarker? = null,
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
)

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

    data object OnNothing : MapTap
}
