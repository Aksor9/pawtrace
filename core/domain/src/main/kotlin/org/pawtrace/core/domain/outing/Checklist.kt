package org.pawtrace.core.domain.outing

import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.NotificationAccess
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.tracking.GatewayStatus
import org.pawtrace.core.domain.tracking.SubjectStatus
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.model.PositionFlag
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration

/** Whether everything is ready to leave (UJ-04). It never stops the user, but it says what is missing. */
public data class Checklist(
    public val gateway: GatewayCheck,
    /** Those that are not archived, sorted by name. */
    public val animals: List<AnimalCheck>,
    public val map: MapCheck,
    public val location: LocationCheck,
    public val notifications: NotificationCheck,
) {
    /** The worst one. An animal that stays at home does not count. */
    public fun lightFor(participants: Set<SubjectId>): CheckLight =
        (animals.filter { it.status.subject.id in participants } + gateway + map + location + notifications)
            .maxOf { it.light }
}

/** From good to bad. */
public enum class CheckLight { GREEN, YELLOW, RED }

public sealed interface Check {
    public val light: CheckLight
}

/** Without the gateway nothing arrives. */
public data class GatewayCheck(
    public val status: GatewayStatus,
) : Check {
    override val light: CheckLight
        get() =
            when (val connection = status.connection) {
                is ConnectionState.Ready -> if (status.battery?.isLow == true) CheckLight.YELLOW else CheckLight.GREEN
                is ConnectionState.Incompatible -> CheckLight.RED
                is ConnectionState.Active -> if (connection.failures == 0) CheckLight.YELLOW else CheckLight.RED
                else -> CheckLight.RED
            }
}

/** What a tracker says about its GPS (RF-SAL-06). */
public enum class GpsCheck(
    public val light: CheckLight,
) {
    READY(CheckLight.GREEN),

    /** The next position is late. */
    DELAYED(CheckLight.YELLOW),

    /** The tracker speaks, but it does not know where it is, or not well enough. */
    NO_FIX(CheckLight.RED),

    /** It can be off, or out of reach. */
    SILENT(CheckLight.RED),

    /** Its key has changed, so its positions do not count yet. */
    SUSPECT(CheckLight.RED),
    NO_TRACKER(CheckLight.RED),
}

public data class AnimalCheck(
    public val status: SubjectStatus,
    /** `null` if it wears no collar. */
    public val outingMode: OutingModeCheck? = null,
    /** What its positions should bring and do not (RF-PRV-05). Without it the app knows less, but it works. */
    public val missingDetails: Set<PositionFlag> = emptySet(),
) : Check {
    override val light: CheckLight
        get() = maxOf(gps.light, batteryLight, if (missingDetails.isEmpty()) CheckLight.GREEN else CheckLight.YELLOW)

    public val gps: GpsCheck
        get() {
            val tracker = status.tracker
            return when {
                tracker == null -> GpsCheck.NO_TRACKER
                status.isTrackerSuspect -> GpsCheck.SUSPECT
                tracker.freshness == Freshness.LIVE -> GpsCheck.READY
                tracker.freshness == Freshness.DELAYED -> GpsCheck.DELAYED
                tracker.isHeard -> GpsCheck.NO_FIX
                else -> GpsCheck.SILENT
            }
        }

    /** Some trackers take a while to say it. */
    public val batteryLight: CheckLight
        get() =
            when (status.battery?.isLow) {
                null -> CheckLight.YELLOW
                true -> CheckLight.RED
                false -> CheckLight.GREEN
            }
}

/** Whether a collar will be faster during the outing (RF-ACT-07). It is a choice, so it has no light. */
public data class OutingModeCheck(
    public val isOn: Boolean,
    /** How often it will speak then. */
    public val interval: Duration,
    /** Its positions go in a public channel, where its firmware would not keep a short interval (SDD §9.8). */
    public val isChannelPublic: Boolean = false,
)

/** Which maps there are without internet. Nobody tells the app where the outing goes. */
public data class MapCheck(
    public val coverage: MapCoverage,
) : Check {
    override val light: CheckLight
        get() =
            when (coverage) {
                MapCoverage.HERE -> CheckLight.GREEN
                MapCoverage.ELSEWHERE, MapCoverage.UNKNOWN_PLACE -> CheckLight.YELLOW
                MapCoverage.NONE -> CheckLight.RED
            }
}

public enum class MapCoverage {
    HERE,

    /** There are maps, but not of this place. */
    ELSEWHERE,

    /** There are maps, but nobody knows where the user is. */
    UNKNOWN_PLACE,
    NONE,
}

/** Without it there are no distances. */
public data class LocationCheck(
    public val whereabouts: UserWhereabouts,
) : Check {
    override val light: CheckLight
        get() =
            when {
                whereabouts.availability == LocationAvailability.AVAILABLE -> CheckLight.GREEN

                // The gateway also knows it.
                whereabouts.place != null -> CheckLight.YELLOW

                else -> CheckLight.RED
            }
}

public data class NotificationCheck(
    public val access: NotificationAccess,
) : Check {
    /** The one that asks for nothing can be off if the user wants. */
    override val light: CheckLight
        get() = if (access.blocked.any { it > Severity.INFO }) CheckLight.RED else CheckLight.GREEN
}
