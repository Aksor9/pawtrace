package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val PositionsEntries =
    listOf(
        SettingEntry(
            Defaults.FRESH_EXPECTED_INTERVAL_SEC,
            R.string.set_fresh_expected_interval_sec,
            Measure.SECONDS,
            isBasic = true,
            help = R.string.set_fresh_expected_interval_sec_help,
        ),
        SettingEntry(
            Defaults.POS_TRACK_DURATION_MIN,
            R.string.set_pos_track_duration_min,
            Measure.MINUTES,
            isBasic = true,
        ),
        SettingEntry(Defaults.FRESH_LIVE_FACTOR, R.string.set_fresh_live_factor, Measure.TIMES),
        SettingEntry(Defaults.FRESH_STALE_AFTER_INTERVALS, R.string.set_fresh_stale_after_intervals, Measure.POSITIONS),
        SettingEntry(Defaults.FRESH_MIN_STALE_AFTER_SEC, R.string.set_fresh_min_stale_after_sec, Measure.SECONDS),
        SettingEntry(Defaults.FRESH_LOST_AFTER_INTERVALS, R.string.set_fresh_lost_after_intervals, Measure.POSITIONS),
        SettingEntry(Defaults.FRESH_MIN_LOST_AFTER_SEC, R.string.set_fresh_min_lost_after_sec, Measure.SECONDS),
        SettingEntry(Defaults.FRESH_OBSERVED_INTERVAL_FIXES, R.string.set_fresh_observed_interval_fixes),
        SettingEntry(Defaults.FRESH_TICK_SEC, R.string.set_fresh_tick_sec, Measure.SECONDS),
        SettingEntry(Defaults.POS_UERE_M, R.string.set_pos_uere_m, Measure.DISTANCE),
        SettingEntry(Defaults.POS_TIME_SKEW_TOLERANCE_SEC, R.string.set_pos_time_skew_tolerance_sec, Measure.SECONDS),
        SettingEntry(Defaults.POS_DEDUP_WINDOW_SEC, R.string.set_pos_dedup_window_sec, Measure.SECONDS),
        SettingEntry(
            Defaults.POS_TRACK_SIMPLIFY_TOLERANCE_M,
            R.string.set_pos_track_simplify_tolerance_m,
            Measure.DISTANCE,
        ),
    )
