package org.pawtrace.core.domain.activity

import kotlin.time.Duration

/**
 * Follows a [Walk] to tell what happened at each point.
 *
 * @param good the points that count, in order.
 */
internal class RouteTracer(
    private val rules: ActivityRules,
    private val good: List<TrackPoint>,
) {
    private val legs = mutableListOf<Leg>()
    private val walk = Walk(rules, rules.longestStep(StepTimes.of(good).median)) { legs.last().stretches += it }
    private val altitudeOf = altitudes()

    init {
        good.forEach { point ->
            val gaps = walk.gaps
            walk.add(point)
            if (legs.isEmpty() || walk.gaps > gaps) legs += Leg()
            legs.last().add(point, walk.distanceM)
        }
    }

    fun route() = ActivityRoute(legs.map { it.trace() })

    /** The same ones that the [Climb] looks at. */
    private fun altitudes(): (TrackPoint) -> Double? {
        val gps: (TrackPoint) -> Double? = { it.altitudeM }
        val ground: (TrackPoint) -> Double? = { it.groundM }
        return rules.elevationSource.choose(
            isGroundKnown = good.all { ground(it) != null },
            gps = gps.takeIf { good.any { point -> it(point) != null } },
            ground = ground,
        ) ?: gps
    }

    private inner class Leg {
        val stretches = mutableListOf<Stretch>()
        private val points = mutableListOf<TrackPoint>()
        private val distancesM = mutableListOf<Double>()

        fun add(
            point: TrackPoint,
            distanceM: Double,
        ) {
            points += point
            distancesM += distanceM
        }

        fun trace(): List<RoutePoint> {
            val altitudesM = altitudesM()
            val speedsKmh = speedsKmh()
            return points.mapIndexed { index, point ->
                RoutePoint(point.time, point.position, distancesM[index], altitudesM[index], speedsKmh[index])
            }
        }

        private fun altitudesM(): List<Double?> {
            val known = points.mapNotNull(altitudeOf)
            var index = 0
            return points.map { point ->
                altitudeOf(point)?.let { known.medianAround(index++, rules.elevationSmoothing shr 1) }
            }
        }

        /** Each stretch ends at a point, and before it there can be others that did not count on their own. */
        private fun speedsKmh(): List<Double?> {
            val speeds = stretches.indices.map(::smoothedKmh)
            var index = 0
            var end = stretches.firstOrNull()?.duration ?: Duration.ZERO
            return points.map { point ->
                val time = point.time - points.first().time
                while (time > end && index < stretches.lastIndex) end += stretches[++index].duration
                // After the last stretch, they did not move any more.
                if (points.size == 1) {
                    null
                } else if (time > end) {
                    0.0
                } else {
                    speeds.getOrElse(index) { 0.0 }
                }
            }
        }

        /**
         * With the stretches around it, as many as the maximum speed looks at. In a leg with fewer, nothing goes
         * faster than that maximum: it would be an error of the GPS.
         */
        private fun smoothedKmh(index: Int): Double {
            val size = minOf(rules.speedSmoothing, stretches.size)
            val end = (index + (size shr 1)).coerceIn(size - 1, stretches.lastIndex)
            val speedKmh = stretches.subList(end - size + 1, end + 1).averageKmh()
            return minOf(speedKmh, walk.maxSpeedKmh ?: speedKmh)
        }
    }
}
