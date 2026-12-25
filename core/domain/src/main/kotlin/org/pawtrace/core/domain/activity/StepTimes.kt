package org.pawtrace.core.domain.activity

import org.pawtrace.core.common.median
import kotlin.time.Duration

/** The times from one position to the next one, which say what a gap is. They are always sorted. */
internal class StepTimes {
    private val sorted = mutableListOf<Duration>()

    /** `null` without any. Only those in the middle matter, and with thousands it is too slow to sort them again. */
    val median: Duration?
        get() {
            if (sorted.isEmpty()) return null
            return sorted.subList((sorted.size - 1) shr 1, (sorted.size shr 1) + 1).median()
        }

    fun add(time: Duration) {
        val found = sorted.binarySearch(time)
        sorted.add(if (found < 0) -(found + 1) else found, time)
    }

    /** Whether the same ones are gaps with both limits. */
    fun hasSameGaps(
        longest: Duration,
        other: Duration,
    ): Boolean = longest == other || countUpTo(longest) == countUpTo(other)

    private fun countUpTo(limit: Duration): Int = -sorted.binarySearch { if (it <= limit) -1 else 1 } - 1

    companion object {
        /** @param points in order. */
        fun of(points: List<TrackPoint>): StepTimes {
            val times = StepTimes()
            times.sorted += points.zipWithNext { from, to -> to.time - from.time }.sorted()
            return times
        }
    }
}
