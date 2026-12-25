package org.pawtrace.core.domain.activity

import org.pawtrace.core.common.median
import kotlin.time.Duration

/** The times from one position to the next one, which say what a gap is. They are always sorted. */
internal class StepTimes {
    private val sorted = mutableListOf<Duration>()

    /** `null` without any. */
    var median: Duration? = null
        private set

    fun add(time: Duration) {
        val found = sorted.binarySearch(time)
        sorted.add(if (found < 0) -(found + 1) else found, time)
        median = sorted.median()
    }

    /** Whether the same ones are gaps with both limits. */
    fun hasSameGaps(
        longest: Duration,
        other: Duration,
    ): Boolean = sorted.none { it > minOf(longest, other) && it <= maxOf(longest, other) }

    companion object {
        /** @param points in order. */
        fun of(points: List<TrackPoint>): StepTimes {
            val times = StepTimes()
            points.zipWithNext { from, to -> to.time - from.time }.forEach(times::add)
            return times
        }
    }
}
