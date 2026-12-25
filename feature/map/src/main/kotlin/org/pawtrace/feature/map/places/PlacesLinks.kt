package org.pawtrace.feature.map.places

import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId

/** Where the list of zones and markers leads. */
class PlacesLinks(
    val onBack: () -> Unit,
    /** `null` for a new one. */
    val onOpenZone: (GeofenceId?) -> Unit,
    /** `null` for a new one. */
    val onOpenMarker: (MarkerId?) -> Unit,
)
