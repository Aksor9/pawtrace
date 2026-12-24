package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId

/** From where a leash measures now. */
internal class LeashOrigin(
    val position: LatLonE7,
    val source: DistanceOrigin,
)

/** `null` if nobody knows where the user is, and there is no marker instead (SDD §13.5). */
internal fun AlertRule.LeashDistance.originIn(
    user: UserPlace?,
    markers: Map<MarkerId, LatLonE7>,
): LeashOrigin? {
    val measuresFromUser = reference == LeashReference.User
    val marker = (reference as? LeashReference.Marker)?.id ?: fallback
    return if (measuresFromUser && user != null) {
        val isGateway = user.source == UserPlaceSource.GATEWAY
        LeashOrigin(user.location.position, if (isGateway) DistanceOrigin.GATEWAY else DistanceOrigin.PHONE)
    } else {
        markers[marker]?.let { LeashOrigin(it, DistanceOrigin.MARKER) }
    }
}

/** Whether some leash that should watch now can not, because it has nowhere to measure from. */
public fun List<AlertRule>.isSomeLeashInactive(
    isOuting: Boolean,
    user: UserPlace?,
    markers: Map<MarkerId, LatLonE7>,
): Boolean =
    filterIsInstance<AlertRule.LeashDistance>().any {
        it.common.enabled && (isOuting || !it.common.outingOnly) && it.originIn(user, markers) == null
    }
