package org.pawtrace.core.domain.activity

import org.pawtrace.core.geo.Geodesy
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The [ActivityStats] of an outing while its positions arrive (RF-EST-05). It gives exactly the same as computing
 * them all at once, and it only repeats the work when a position changes what the others mean: one that arrives
 * late, or that shows that the tracker is slower than what it seemed.
 *
 * @param user where the user is. It has to know each moment before somebody asks for the [stats].
 * @param from when the outing started.
 */
public class ActivityAccumulator(
    private val rules: ActivityRules,
    private val user: UserPath?,
    private val from: Instant,
) {
    private val arrived = mutableListOf<TrackPoint>()
    private var known = Known()

    /** The points can arrive in any order. */
    public fun add(point: TrackPoint) {
        if (point.time < from) return
        val found = arrived.binarySearch(point, TrackPoint.ORDER)
        val index = if (found < 0) -(found + 1) else found
        arrived.add(index, point)
        if (index == arrived.lastIndex) {
            known.add(point)
        } else {
            known = Known().also { arrived.forEach(it::add) }
        }
    }

    public fun stats(until: Instant): ActivityStats = known.stats(until - from)

    /** What comes from the points of [arrived], in order. */
    private inner class Known {
        private val filter = rules.filter()
        private val good = mutableListOf<TrackPoint>()
        private val steps = StepTimes()
        private var walk = Walk(rules, rules.longestStep(median = null))
        private val farthest = FarthestMeter()

        fun add(point: TrackPoint) {
            if (!filter.accepts(point)) return
            good.lastOrNull()?.let { steps.add(point.time - it.time) }
            good += point
            val longest = rules.longestStep(steps.median)
            if (steps.hasSameGaps(walk.longest, longest)) {
                walk.add(point)
            } else {
                walk = Walk(rules, longest).also { good.forEach(it::add) }
            }
        }

        fun stats(span: Duration) = walk.stats(steps.median, user?.let { farthest.measure(good, it) }, span)
    }
}

/** Step 10 of SDD §10.6, without measuring again what cannot change. */
private class FarthestMeter {
    private var farthestM: Double? = null
    private var settled = 0
    private var revision = 0

    fun measure(
        points: List<TrackPoint>,
        user: UserPath,
    ): Double? {
        if (revision != user.revision) {
            farthestM = null
            settled = 0
            revision = user.revision
        }
        while (settled < points.size && points[settled].time <= user.knownUntil) {
            farthestM = farthest(farthestM, user.distanceM(points[settled]))
            settled++
        }
        // The next point of the user will say better where they were then.
        val open = points.subList(settled, points.size).mapNotNull(user::distanceM).maxOrNull()
        return farthest(farthestM, open)
    }

    private fun farthest(
        one: Double?,
        other: Double?,
    ) = listOfNotNull(one, other).maxOrNull()
}
