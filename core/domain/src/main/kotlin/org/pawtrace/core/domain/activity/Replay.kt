package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * An outing seen again (RF-SAL-04): what the map could show at each moment. Between two positions it does not make
 * up any other, so an animal waits in the last one, which gets old, as it did then.
 */
public class Replay(
    private val routes: OutingRoutes,
) {
    private val animals = routes.animals.mapValues { it.value.points }

    /** Those that nobody had heard yet are not there. */
    public fun placesAt(moment: Instant): Map<SubjectId, ReplayPlace> =
        buildMap {
            animals.forEach { (id, points) ->
                val point = points.lastAt(moment) ?: return@forEach
                val age = moment - point.time
                put(id, ReplayPlace(point, age, routes.thresholds[id]?.at(age) ?: Freshness.STALE))
            }
        }

    /** `null` where nobody knows the way of the user, because their place has no age on the map. */
    public fun userAt(moment: Instant): LatLonE7? =
        routes.user.legs
            .find { moment in it.first().time..it.last().time }
            ?.lastAt(moment)
            ?.position

    /** The points are in order, and there can be thousands. */
    private fun List<RoutePoint>.lastAt(moment: Instant): RoutePoint? {
        val found = binarySearchBy(moment) { it.time }
        // If it is not there, the search says where it would go.
        return getOrNull(if (found >= 0) found else -(found + 1) - 1)
    }
}

/** Where an animal was known to be at some moment. */
public data class ReplayPlace(
    public val point: RoutePoint,
    /** How old the position was then. */
    public val age: Duration,
    /** Without the alerts of then. */
    public val freshness: Freshness,
)
