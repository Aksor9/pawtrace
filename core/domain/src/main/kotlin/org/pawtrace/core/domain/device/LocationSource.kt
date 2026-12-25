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
 * @property interval wanted time between locations. The system may deliver them faster or slower.
 * @property minDistanceM without this movement there is no new location.
 */
public data class LocationPace(
    val interval: Duration,
    val minDistanceM: Int = 0,
) {
    init {
        require(interval.isPositive()) { "The interval must be positive" }
        require(minDistanceM >= 0) { "Negative distance" }
    }

    public companion object {
        public fun of(
            use: LocationUse,
            settings: AppSettings,
        ): LocationPace =
            when (use) {
                LocationUse.NAVIGATION -> {
                    LocationPace(settings[Defaults.LOC_NAVIGATION_INTERVAL_SEC].seconds)
                }

                // This one and the next one have no minimum distance, because someone who rests is still there.
                LocationUse.MAP -> {
                    LocationPace(settings[Defaults.LOC_MAP_INTERVAL_SEC].seconds)
                }

                LocationUse.ALERTS -> {
                    LocationPace(settings[Defaults.STATS_USER_TRACK_INTERVAL_SEC].seconds)
                }

                LocationUse.TRACK -> {
                    LocationPace(
                        settings[Defaults.STATS_USER_TRACK_INTERVAL_SEC].seconds,
                        settings[Defaults.STATS_USER_TRACK_MIN_DISTANCE_M],
                    )
                }
            }
    }
}

public enum class LocationUse {
    /** The user follows an arrow and looks at each step. */
    NAVIGATION,

    /** The map is on screen. */
    MAP,

    /** The distances of the alerts, with the screen off. */
    ALERTS,

    /** Recording of the outing with the screen off (RF-EST-04). */
    TRACK,
}

public enum class LocationAvailability {
    AVAILABLE,
    TURNED_OFF,

    /** Neither is there with an approximate location, whose error of two kilometres is of no use here. */
    NO_PERMISSION,
}
