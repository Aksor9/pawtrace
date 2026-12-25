package org.pawtrace.core.domain.activity

import org.pawtrace.core.common.asPercentOf
import org.pawtrace.core.geo.Geodesy
import kotlin.time.Duration
import kotlin.time.Instant

/** What somebody did in an outing (RF-EST-01), always with how much can be trusted (RF-EST-03). */
public data class ActivityStats(
    /** At least this one, because nobody goes in a straight line from one position to the next one. */
    public val distanceM: Double = 0.0,
    /** From the first good position to the last one, with the gaps in between. */
    public val duration: Duration = Duration.ZERO,
    public val movingTime: Duration = Duration.ZERO,
    /** Only while they were moving. `null` if they never were. */
    public val movingSpeedKmh: Double? = null,
    /** `null` with fewer than two positions in a row. */
    public val maxSpeedKmh: Double? = null,
    /** `null` if nobody knows the altitude. */
    public val climb: Climb? = null,
    /** From the user, the farthest. `null` if nobody knows where the user was, or if this is the user. */
    public val farthestM: Double? = null,
    public val quality: DataQuality = DataQuality(),
) {
    /** Without the gaps, because what they walked in them is not in [distanceM]. */
    public val averageSpeedKmh: Double?
        get() = (duration - quality.gapTime).takeIf { it.isPositive() }?.let { Geodesy.speedKmh(distanceM, it) }

    public companion object {
        /** Changes with the algorithm, so that what was computed with another one is computed again. */
        public const val ALGORITHM_VERSION: Int = 1

        /**
         * All at once. An [ActivityAccumulator] gives the same while the points arrive.
         *
         * @param points in any order.
         * @param user where the user was. `null` for the user's own activity.
         * @param period that of the outing. The points out of it do not count.
         */
        public fun of(
            points: Collection<TrackPoint>,
            user: UserPath?,
            rules: ActivityRules,
            period: ClosedRange<Instant>,
        ): ActivityStats {
            val good = goodOf(points.filter { it.time in period }, rules)
            val interval = StepTimes.of(good).median
            val walk = Walk(rules, rules.longestStep(interval))
            good.forEach(walk::add)
            val farthestM = good.mapNotNull { user?.distanceM(it) }.maxOrNull()
            return walk.stats(interval, farthestM, period.endInclusive - period.start)
        }

        /** Steps 1 to 3 of SDD §10.6. */
        internal fun goodOf(
            points: Collection<TrackPoint>,
            rules: ActivityRules,
        ): List<TrackPoint> {
            val filter = rules.filter()
            return points.sortedWith(TrackPoint.ORDER).filter(filter::accepts)
        }
    }
}

/** Of the smoothed altitude, so that an error of the GPS is not a peak. */
public data class Climb(
    public val gainM: Double,
    public val lossM: Double,
    public val lowestM: Double,
    public val highestM: Double,
)

/** How much the metrics know. */
public data class DataQuality(
    /** How many positions are good. */
    public val fixes: Int = 0,
    /** The usual time from one position to the next one. `null` with fewer than two. */
    public val interval: Duration? = null,
    /** How many times nobody knows the way. */
    public val gaps: Int = 0,
    public val gapTime: Duration = Duration.ZERO,
    /** How much of the outing has a known way. */
    public val coveragePct: Int = 0,
    public val level: QualityLevel = QualityLevel.LOW,
)

public enum class QualityLevel { LOW, MEDIUM, HIGH }

/** @param span how long the outing took. */
internal fun Walk.stats(
    interval: Duration?,
    farthestM: Double?,
    span: Duration,
): ActivityStats {
    val coveragePct = if (fixes > 1) followed.asPercentOf(span) else 0
    return ActivityStats(
        distanceM = distanceM,
        duration = followed + gapTime,
        movingTime = movingTime,
        movingSpeedKmh = movingTime.takeIf { it.isPositive() }?.let { Geodesy.speedKmh(movingM, it) },
        maxSpeedKmh = maxSpeedKmh,
        climb = climb,
        farthestM = farthestM,
        quality = DataQuality(fixes, interval, gaps, gapTime, coveragePct, rules.qualityOf(interval, coveragePct)),
    )
}
