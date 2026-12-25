package org.pawtrace.core.designsystem.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.pawtrace.core.designsystem.R
import java.text.NumberFormat
import kotlin.time.Duration
import kotlin.time.DurationUnit

/** How long something lasts when the minutes say nothing, for example "46 h". It is never longer than that. */
@Composable
fun wholeHoursText(duration: Duration): String {
    val hours = duration.inWholeHours.toInt()
    return if (hours > 0) stringResource(R.string.duration_whole_hours, hours) else durationText(duration)
}

/** Something very short, for example "0.72 s". */
@Composable
fun secondsText(duration: Duration): String {
    val seconds = duration.toDouble(DurationUnit.SECONDS)
    return stringResource(
        R.string.quantity,
        seconds.format(2, LocalConfiguration.current.locales[0]),
        stringResource(R.string.unit_seconds),
    )
}

/** A part of the whole, from 0 to 1, for example "4.8 %". */
@Composable
fun percentText(part: Double): String =
    NumberFormat
        .getPercentInstance(LocalConfiguration.current.locales[0])
        .apply { maximumFractionDigits = 1 }
        .format(part)
