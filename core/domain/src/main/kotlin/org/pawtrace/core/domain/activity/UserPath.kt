package org.pawtrace.core.domain.activity

import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.LatLonE7
import kotlin.time.Instant

/** Where the user was at each moment of an outing, from their own track. */
public class UserPath(
    private val rules: ActivityRules,
) {
    private val filter = rules.filter()
    private val good = mutableListOf<TrackPoint>()
    private val steps = StepTimes()
    private var longest = rules.longestStep(median = null)

    /** Changes when something that it said before is not true any more. */
    internal var revision: Int = 0
        private set

    /** Until then, nothing that arrives changes what it says, unless [revision] changes. */
    internal val knownUntil: Instant get() = good.lastOrNull()?.time ?: Instant.DISTANT_PAST

    /** The phone gives them in order. An older one would be impossible, so it does not count. */
    public fun add(point: TrackPoint) {
        if (!filter.accepts(point)) return
        good.lastOrNull()?.let { steps.add(point.time - it.time) }
        good += point
        val limit = rules.longestStep(steps.median)
        if (!steps.hasSameGaps(longest, limit)) revision++
        longest = limit
    }

    /** From the user to [point], or `null` if nobody knows where the user was then. */
    internal fun distanceM(point: TrackPoint): Double? =
        positionAt(point.time)?.let { Geodesy.distanceM(it, point.position) }

    /** In a straight line between two points, unless there is a gap. */
    private fun positionAt(time: Instant): LatLonE7? {
        val found = good.binarySearchBy(time) { it.time }
        val next = if (found < 0) -(found + 1) else found
        val before = good.getOrNull(next - 1)
        val after = good.getOrNull(next)
        return when {
            found >= 0 -> good[found].position
            before != null && after != null -> between(before, after, time)
            else -> listOfNotNull(before, after).find { isNear(it, time) }?.position
        }
    }

    private fun between(
        from: TrackPoint,
        to: TrackPoint,
        time: Instant,
    ): LatLonE7? {
        val whole = to.time - from.time
        val bearingDeg = Geodesy.initialBearingDeg(from.position, to.position)
        return when {
            whole > longest -> {
                null
            }

            bearingDeg == null -> {
                from.position
            }

            else -> {
                val distanceM = Geodesy.distanceM(from.position, to.position) * ((time - from.time) / whole)
                Geodesy.destination(from.position, bearingDeg, distanceM)
            }
        }
    }

    /** At the ends there is only one point, which is good for a while. */
    private fun isNear(
        point: TrackPoint,
        time: Instant,
    ) = (time - point.time).absoluteValue <= rules.longestStep(median = null)
}
