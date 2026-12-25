package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val OutingsEntries =
    listOf(
        SettingEntry(
            Defaults.OUTING_INCLUDE_PREVIOUS_MIN,
            R.string.set_outing_include_previous_min,
            Measure.MINUTES,
            isBasic = true,
        ),
        SettingEntry(Defaults.STATS_WEEK_STARTS_ON, R.string.set_stats_week_starts_on, isBasic = true),
        SettingEntry(Defaults.STATS_ELEVATION_SOURCE, R.string.set_stats_elevation_source, isBasic = true),
        SettingEntry(
            Defaults.STATS_USER_TRACK_INTERVAL_SEC,
            R.string.set_stats_user_track_interval_sec,
            Measure.SECONDS,
        ),
        SettingEntry(
            Defaults.STATS_USER_TRACK_MIN_DISTANCE_M,
            R.string.set_stats_user_track_min_distance_m,
            Measure.DISTANCE,
        ),
        SettingEntry(Defaults.STATS_MAX_SPEED_KMH, R.string.set_stats_max_speed_kmh, Measure.SPEED),
        SettingEntry(Defaults.STATS_MAX_UNCERTAINTY_M, R.string.set_stats_max_uncertainty_m, Measure.DISTANCE),
        SettingEntry(Defaults.STATS_STATIONARY_JITTER_M, R.string.set_stats_stationary_jitter_m, Measure.DISTANCE),
        SettingEntry(Defaults.STATS_MOVING_SPEED_KMH, R.string.set_stats_moving_speed_kmh, Measure.SPEED),
        SettingEntry(Defaults.STATS_GAP_FACTOR, R.string.set_stats_gap_factor, Measure.TIMES),
        SettingEntry(Defaults.STATS_SPEED_SMOOTHING_FIXES, R.string.set_stats_speed_smoothing_fixes),
        SettingEntry(Defaults.STATS_ELEVATION_SMOOTHING_FIXES, R.string.set_stats_elevation_smoothing_fixes),
        SettingEntry(
            Defaults.STATS_ELEVATION_HYSTERESIS_M,
            R.string.set_stats_elevation_hysteresis_m,
            Measure.DISTANCE,
        ),
        SettingEntry(
            Defaults.STATS_QUALITY_GOOD_COVERAGE_PCT,
            R.string.set_stats_quality_good_coverage_pct,
            Measure.PERCENT,
        ),
        SettingEntry(
            Defaults.STATS_QUALITY_GOOD_INTERVAL_SEC,
            R.string.set_stats_quality_good_interval_sec,
            Measure.SECONDS,
        ),
        SettingEntry(
            Defaults.STATS_QUALITY_POOR_COVERAGE_PCT,
            R.string.set_stats_quality_poor_coverage_pct,
            Measure.PERCENT,
        ),
        SettingEntry(
            Defaults.STATS_QUALITY_POOR_INTERVAL_SEC,
            R.string.set_stats_quality_poor_interval_sec,
            Measure.SECONDS,
        ),
    )
