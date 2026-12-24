package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.model.UserLocation
import kotlin.time.Duration

/** Location of the user, from the phone and without Google services (ADR-007). */
public interface LocationSource {
    /** Whether locations can arrive. It changes when the user turns the GPS or the permission on or off. */
    public val availability: Flow<LocationAvailability>

    /**
     * Locations while someone collects, and not a moment longer: the GPS is off without collectors.
     *
     * @param interval wanted time between locations. The system may deliver them faster or slower.
     */
    public fun locations(interval: Duration): Flow<UserLocation>
}

public enum class LocationAvailability {
    AVAILABLE,
    TURNED_OFF,
    NO_PERMISSION,
}
