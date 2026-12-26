package org.pawtrace.feature.map.measure

import androidx.compose.runtime.Immutable
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.feature.map.places.Around

/** A straight line from a point that the user fixes to the middle of the map (RF-MAP-10). */
@Immutable
data class MeasureUiState(
    /** `null` until the user fixes the first point. */
    val from: LatLonE7? = null,
    /** Where the map looks at the beginning. Empty if nobody knows. */
    val start: List<LatLonE7> = emptyList(),
    /** `null` until it is read. */
    val around: Around? = null,
)
