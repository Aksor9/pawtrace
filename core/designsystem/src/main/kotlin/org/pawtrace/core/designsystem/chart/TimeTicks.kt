package org.pawtrace.core.designsystem.chart

import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/** Round moments for people, such as 10:00, 10:30 and 11:00. There are [most] of them or fewer. */
internal fun timeTicks(
    period: ClosedRange<Instant>,
    most: Int,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Instant> {
    val length = period.endInclusive - period.start
    // One more can fit between them, at the start.
    val step = STEPS.find { length < it * most } ?: if (most > 0) wholeDays(length, most) else return emptyList()
    val offset = zone.rules.getOffset(period.start.toJavaInstant()).totalSeconds
    val before = (period.start.epochSeconds + offset).mod(step.inWholeSeconds)
    val first = Instant.fromEpochSeconds(period.start.epochSeconds - before)
    return generateSequence(
        first,
    ) { it + step }.takeWhile { it <= period.endInclusive }.filter { it in period }.toList()
}

private fun wholeDays(
    length: Duration,
    most: Int,
) = (length.inWholeDays / most + 1).days

private val STEPS =
    listOf(1.minutes, 2.minutes, 5.minutes, 10.minutes, 15.minutes, 30.minutes) +
        listOf(1.hours, 2.hours, 3.hours, 6.hours, 12.hours, 1.days)
