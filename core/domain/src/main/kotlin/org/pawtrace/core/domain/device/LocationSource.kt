package org.pawtrace.core.domain.device

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.UserLocation
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Location of the user, from the phone and without Google services (ADR-007). */
public interface LocationSource {
    /**
     * Whether locations can arrive. It changes when the user turns the GPS on or off. Android does not
     * announce that the user gives or takes the permission, so collect it again after asking for it.
     */
    public val availability: Flow<LocationAvailability>

    /**
     * Locations while someone collects, and not a moment longer: the GPS is off without collectors.
     * It completes at once without the permission.
     */
    public fun locations(pace: LocationPace): Flow<UserLocation>
}

/**
 * How often the GPS works. This is what saves battery (RNF-BAT-02), and not a lower accuracy, because
 * the balanced accuracy of some phones needs mobile masts or Wi-Fi, and there are none in the mountains.
 *
 * There is no minimum distance: it saves nothing, and someone who rests has to be still there.
 *
 * @property interval wanted time between locations. The system may deliver them faster or slower.
 */
public data class LocationPace(
    val interval: Duration,
) {
    init {
        require(interval.isPositive()) { "The interval must be positive" }
    }

    public companion object {
        public fun of(
            use: LocationUse,
            settings: AppSettings,
        ): LocationPace =
            LocationPace(
                when (use) {
                    LocationUse.NAVIGATION -> settings[Defaults.LOC_NAVIGATION_INTERVAL_SEC]
                    LocationUse.MAP -> settings[Defaults.LOC_MAP_INTERVAL_SEC]
                    LocationUse.BACKGROUND -> settings[Defaults.STATS_USER_TRACK_INTERVAL_SEC]
                }.seconds,
            )
    }
}

public enum class LocationUse {
    /** The user follows an arrow and looks at each step. */
    NAVIGATION,

    /** The map is on screen. */
    MAP,

    /** The distances of the alerts and the track of the user (RF-EST-04), with the screen off. */
    BACKGROUND,
}

public enum class LocationAvailability {
    AVAILABLE,
    TURNED_OFF,

    /** Neither is there with an approximate location, whose error of two kilometres is of no use here. */
    NO_PERMISSION,
}
