package org.pawtrace.core.domain.activity

import org.pawtrace.core.model.LatLonE7
import kotlin.time.Duration
import kotlin.time.Instant

/** The way of somebody in an outing (RF-EST-06), with the figures that their [ActivityStats] sum up. */
public data class ActivityRoute(
    /** In order. From the end of one to the start of the next one, nobody knows the way (RF-EST-03). */
    public val legs: List<List<RoutePoint>> = emptyList(),
) {
    public val points: List<RoutePoint> get() = legs.flatten()

    /** The way in a [part] of the outing. What they had covered before still counts in [RoutePoint.distanceM]. */
    public fun during(part: ClosedRange<Instant>): ActivityRoute =
        ActivityRoute(legs.map { leg -> leg.filter { it.time in part } }.filter { it.isNotEmpty() })

    /**
     * How long each part took, such as each kilometre (RF-EST-07). The time of the gaps does not count, because what
     * they walked in them does not either.
     *
     * @param lengthM of each part. The last one can be shorter.
     */
    public fun splits(lengthM: Double): List<Split> {
        require(lengthM > 0) { "Expected a length" }
        val times = mutableListOf(Duration.ZERO)
        var elapsed = Duration.ZERO
        legs.forEach { leg ->
            leg.zipWithNext().forEach { (from, to) ->
                val duration = to.time - from.time
                while (to.distanceM >= times.size * lengthM) {
                    val part = (times.size * lengthM - from.distanceM) / (to.distanceM - from.distanceM)
                    times += elapsed + duration * part
                }
                elapsed += duration
            }
        }
        val whole = times.zipWithNext { from, to -> Split(lengthM, to - from) }
        val rest = (legs.lastOrNull()?.last()?.distanceM ?: 0.0) - whole.size * lengthM
        return if (rest > 0) whole + Split(rest, elapsed - times.last()) else whole
    }

    public companion object {
        /**
         * The points mean the same as in [ActivityStats.of].
         *
         * @param points in any order.
         * @param period that of the outing. The points out of it do not count.
         */
        public fun of(
            points: Collection<TrackPoint>,
            rules: ActivityRules,
            period: ClosedRange<Instant>,
        ): ActivityRoute {
            val good = ActivityStats.goodOf(points.filter { it.time in period }, rules)
            return RouteTracer(rules, good).route()
        }
    }
}

public data class RoutePoint(
    public val time: Instant,
    public val position: LatLonE7,
    /** What they had covered until then. */
    public val distanceM: Double,
    /** Smoothed, as in [Climb]. `null` if nobody knows it. */
    public val altitudeM: Double?,
    /** Smoothed, as in [ActivityStats.maxSpeedKmh]. `null` if there is no other position to compare with. */
    public val speedKmh: Double?,
)

/** A part of a route. */
public data class Split(
    public val distanceM: Double,
    public val duration: Duration,
)
