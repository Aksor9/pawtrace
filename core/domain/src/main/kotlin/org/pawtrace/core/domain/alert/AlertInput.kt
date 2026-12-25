package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.Subject
import kotlin.time.Instant

/** All that the rules look at. The same input always gives the same alerts. */
public data class AlertInput(
    public val now: Instant,
    public val rules: List<AlertRule>,
    public val animals: List<WatchedAnimal>,
    public val settings: AppSettings,
    public val link: GatewayLink,
    /** Since when someone waits for positions: the start of the outing or, without one, that of the app. */
    public val watchingSince: Instant,
    /** `null` if nobody knows it now. */
    public val user: UserPlace? = null,
    public val outing: Outing? = null,
    public val places: AlertPlaces = AlertPlaces(),
)

public data class WatchedAnimal(
    public val subject: Subject,
    public val own: EffectiveSubjectSettings,
    public val pace: Pace,
    public val groups: Set<GroupId> = emptySet(),
    /** Those of its tracker, newest first, as far back as the rules need. */
    public val fixes: List<PositionFix> = emptyList(),
    public val batteryPct: Int? = null,
)

/** Fixed places that the rules can name. */
public data class AlertPlaces(
    public val geofences: Map<GeofenceId, Geofence> = emptyMap(),
    public val markers: Map<MarkerId, LatLonE7> = emptyMap(),
)

/** What the connection with the gateway means for the alerts. */
public sealed interface GatewayLink {
    /** The user does not want one, so nothing is missing. */
    public data object Unwanted : GatewayLink

    public data class Down(
        public val since: Instant,
    ) : GatewayLink

    public data class Listening(
        public val since: Instant,
    ) : GatewayLink
}
