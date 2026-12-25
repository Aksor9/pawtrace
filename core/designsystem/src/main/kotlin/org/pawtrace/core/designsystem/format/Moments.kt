package org.pawtrace.core.designsystem.format

import android.content.Context
import android.text.format.DateUtils
import java.time.LocalDate
import java.time.ZoneId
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

/**
 * The day, with its name: "Saturday, March 14". The year is there only if it is another one. It goes at the
 * beginning, where the languages that write the days in lower case use a capital too.
 */
fun Context.dayText(at: Instant): String {
    val style = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY
    val locale = resources.configuration.locales[0]
    return DateUtils.formatDateTime(this, at.toEpochMilliseconds(), style).replaceFirstChar { it.titlecase(locale) }
}

internal fun Instant.toLocalDate(): LocalDate = toJavaInstant().atZone(ZoneId.systemDefault()).toLocalDate()
