package org.pawtrace.core.designsystem.format

import android.content.Context
import android.text.format.DateUtils
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Instant
import kotlin.time.toJavaInstant

// As the phone writes them, with the 12 or 24 hours that the user prefers.

/** The time, and the day too if it is not today. An age would get old on screen. */
fun Context.momentText(
    at: Instant,
    now: Instant,
): String {
    val day = if (at.toLocalDate() == now.toLocalDate()) 0 else DateUtils.FORMAT_SHOW_DATE
    return DateUtils.formatDateTime(this, at.toEpochMilliseconds(), DateUtils.FORMAT_SHOW_TIME or day)
}

/** The day and the time with its seconds, to compare it with other logs. */
fun Context.secondText(at: Instant): String =
    DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.SHORT, FormatStyle.MEDIUM)
        .withLocale(resources.configuration.locales[0])
        .format(at.toJavaInstant().atZone(ZoneId.systemDefault()))

/**
 * The day, with its name: "Saturday, March 14". The year is there only if it is another one. It goes at the
 * beginning, where the languages that write the days in lower case use a capital too.
 */
fun Context.dayText(at: Instant): String {
    val style = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
    val locale = resources.configuration.locales[0]
    return DateUtils.formatDateTime(this, at.toEpochMilliseconds(), style).replaceFirstChar { it.titlecase(locale) }
}

/** Where there is little room: "Mar 14, 2026". */
fun Context.shortDayText(at: Instant): String {
    val style = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH
    return DateUtils.formatDateTime(this, at.toEpochMilliseconds(), style)
}

/** The days from [start] to the one before [end]: "Dec 14 – 20, 2026". */
fun Context.daysText(
    start: LocalDate,
    end: LocalDate,
): String = rangeText(start, end, DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH)

/** "December 2026". */
fun Context.monthText(start: LocalDate): String {
    val style = DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_NO_MONTH_DAY
    val locale = resources.configuration.locales[0]
    return rangeText(start, start.plusMonths(1), style).replaceFirstChar { it.titlecase(locale) }
}

private fun Context.rangeText(
    start: LocalDate,
    end: LocalDate,
    style: Int,
): String {
    val (from, to) = listOf(start, end).map { it.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    return DateUtils.formatDateRange(this, from, to, style or DateUtils.FORMAT_SHOW_DATE)
}

internal fun Instant.toLocalDate(): LocalDate = toJavaInstant().atZone(ZoneId.systemDefault()).toLocalDate()
