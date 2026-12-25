package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val SearchEntries =
    listOf(
        SettingEntry(
            Defaults.CMD_OUTING_MODE_ENABLED,
            R.string.set_cmd_outing_mode_enabled,
            isBasic = true,
            help = R.string.set_cmd_outing_mode_enabled_help,
        ),
        SettingEntry(
            Defaults.CMD_OUTING_MODE_INTERVAL_SEC,
            R.string.set_cmd_outing_mode_interval_sec,
            Measure.SECONDS,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.CMD_SEARCH_MODE_INTERVAL_SEC,
            R.string.set_cmd_search_mode_interval_sec,
            Measure.SECONDS,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.CMD_SEARCH_MODE_MAX_DURATION_MIN,
            R.string.set_cmd_search_mode_max_duration_min,
            Measure.MINUTES,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL,
            R.string.set_cmd_search_mode_auto_on_critical,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.CMD_OUTING_MODE_GPS_UPDATE_INTERVAL_SEC,
            R.string.set_cmd_outing_mode_gps_update_interval_sec,
            Measure.SECONDS,
        ),
        SettingEntry(
            Defaults.CMD_SEARCH_MODE_GPS_UPDATE_INTERVAL_SEC,
            R.string.set_cmd_search_mode_gps_update_interval_sec,
            Measure.SECONDS,
        ),
        SettingEntry(Defaults.CMD_SEARCH_MODE_EXPLAINED, R.string.set_cmd_search_mode_explained),
        SettingEntry(Defaults.CMD_MAX_PER_MINUTE, R.string.set_cmd_max_per_minute),
        SettingEntry(Defaults.CMD_TIMEOUT_SEC, R.string.set_cmd_timeout_sec, Measure.SECONDS),
        SettingEntry(
            Defaults.CMD_INTERVAL_RESTORE_RETRY_SEC,
            R.string.set_cmd_interval_restore_retry_sec,
            Measure.SECONDS,
        ),
        SettingEntry(Defaults.CMD_INTERVAL_RESTORE_MAX_RETRIES, R.string.set_cmd_interval_restore_max_retries),
        SettingEntry(Defaults.SEARCH_NEAR_DISTANCE_M, R.string.set_search_near_distance_m, Measure.DISTANCE),
        SettingEntry(Defaults.SEARCH_SILENCE_MIN, R.string.set_search_silence_min, Measure.MINUTES),
        SettingEntry(Defaults.SEARCH_MOVEMENT_MIN_FIXES, R.string.set_search_movement_min_fixes),
        SettingEntry(
            Defaults.SEARCH_BATTERY_TREND_MIN_HOURS,
            R.string.set_search_battery_trend_min_hours,
            Measure.HOURS,
        ),
        SettingEntry(
            Defaults.SEARCH_BATTERY_TREND_MAX_HOURS,
            R.string.set_search_battery_trend_max_hours,
            Measure.HOURS,
        ),
        SettingEntry(Defaults.SEARCH_SIGNAL_PACKETS, R.string.set_search_signal_packets),
        SettingEntry(Defaults.SEARCH_SIGNAL_TREND_DB, R.string.set_search_signal_trend_db, Measure.DECIBELS),
        SettingEntry(Defaults.SEARCH_SIGNAL_WEAK_DBM, R.string.set_search_signal_weak_dbm, Measure.DBM),
        SettingEntry(Defaults.SEARCH_SIGNAL_STRONG_DBM, R.string.set_search_signal_strong_dbm, Measure.DBM),
    )
