package org.pawtrace.core.domain.activity

import org.pawtrace.core.domain.settings.WeekStart
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.time.toJavaInstant

public enum class PeriodKind { WEEK, MONTH, YEAR }

/** All that an animal did in a week, a month or a year (RF-EST-08). */
public data class PeriodTotals(
    /** Its first day. */
    public val start: LocalDate,
    public val outings: Int = 0,
    public val distanceM: Double = 0.0,
    public val movingTime: Duration = Duration.ZERO,
    /** Of the outings in which somebody knows it. `null` if there is none. */
    public val gainM: Double? = null,
    /** In how many outings there was so little data that the real numbers can be very different. */
    public val poorOutings: Int = 0,
) {
    internal operator fun plus(stats: ActivityStats) =
        copy(
            outings = outings + 1,
            distanceM = distanceM + stats.distanceM,
            movingTime = movingTime + stats.movingTime,
            gainM = listOfNotNull(gainM, stats.climb?.gainM).takeIf { it.isNotEmpty() }?.sum(),
            poorOutings = if (stats.quality.level == QualityLevel.LOW) poorOutings + 1 else poorOutings,
        )
}

/** The days of the user. */
public class ActivityCalendar(
    private val weekStart: WeekStart,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    public fun startOf(
        kind: PeriodKind,
        time: Instant,
    ): LocalDate {
        val day = time.toJavaInstant().atZone(zone).toLocalDate()
        return when (kind) {
            PeriodKind.WEEK -> day.with(TemporalAdjusters.previousOrSame(firstDay))
            PeriodKind.MONTH -> day.with(TemporalAdjusters.firstDayOfMonth())
            PeriodKind.YEAR -> day.with(TemporalAdjusters.firstDayOfYear())
        }
    }

    /** @param count negative for those of before. */
    public fun next(
        kind: PeriodKind,
        start: LocalDate,
        count: Int = 1,
    ): LocalDate =
        when (kind) {
            PeriodKind.WEEK -> start.plusWeeks(count.toLong())
            PeriodKind.MONTH -> start.plusMonths(count.toLong())
            PeriodKind.YEAR -> start.plusYears(count.toLong())
        }

    private val firstDay: DayOfWeek
        get() =
            when (weekStart) {
                WeekStart.MONDAY -> DayOfWeek.MONDAY
                WeekStart.SUNDAY -> DayOfWeek.SUNDAY
            }
}

/**
 * One after another, from that of the first outing to that of [now], also if nothing happened in it. An outing counts
 * on the day when it started.
 *
 * @param atLeast how many of them, although the first ones are before the first outing.
 */
public fun List<AnimalOuting>.totalsPer(
    kind: PeriodKind,
    calendar: ActivityCalendar,
    now: Instant,
    atLeast: Int = 1,
): List<PeriodTotals> {
    val byStart = groupBy { calendar.startOf(kind, it.outing.startedAt) }
    val current = calendar.startOf(kind, now)
    // The clock of the phone can go back.
    val last = maxOf(byStart.keys.maxOrNull() ?: current, current)
    val first = minOf(byStart.keys.minOrNull() ?: current, calendar.next(kind, last, count = 1 - atLeast))
    return generateSequence(first) { calendar.next(kind, it) }
        .takeWhile { it <= last }
        .map { start -> byStart[start].orEmpty().fold(PeriodTotals(start)) { totals, one -> totals + one.stats } }
        .toList()
}
