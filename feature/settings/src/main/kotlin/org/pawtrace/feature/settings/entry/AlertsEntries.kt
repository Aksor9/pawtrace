package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val AlertsEntries =
    listOf(
        SettingEntry(
            Defaults.ALERT_LEASH_DISTANCE_M,
            R.string.set_alert_leash_distance_m,
            Measure.DISTANCE,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.ALERT_LOW_BATTERY_PCT,
            R.string.set_alert_low_battery_pct,
            Measure.PERCENT,
            isBasic = true,
        ),
        SettingEntry(Defaults.ALERT_SNOOZE_SEC, R.string.set_alert_snooze_sec, Measure.SECONDS, isBasic = true),
        SettingEntry(
            Defaults.ALERT_CRITICAL_REPEAT_SEC,
            R.string.set_alert_critical_repeat_sec,
            Measure.SECONDS,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.ALERT_CRITICAL_FULL_SCREEN,
            R.string.set_alert_critical_full_screen,
            isBasic = true,
            help = R.string.set_alert_critical_full_screen_help,
        ),
        SettingEntry(
            Defaults.ALERT_LEASH_CRITICAL_MULTIPLIER,
            R.string.set_alert_leash_critical_multiplier,
            Measure.TIMES,
        ),
        SettingEntry(Defaults.ALERT_LEASH_HYSTERESIS_PCT, R.string.set_alert_leash_hysteresis_pct, Measure.PERCENT),
        SettingEntry(Defaults.ALERT_CONFIRM_FIXES, R.string.set_alert_confirm_fixes),
        SettingEntry(Defaults.ALERT_MAX_UNCERTAINTY_M, R.string.set_alert_max_uncertainty_m, Measure.DISTANCE),
        SettingEntry(
            Defaults.ALERT_USER_POSITION_MAX_AGE_SEC,
            R.string.set_alert_user_position_max_age_sec,
            Measure.SECONDS,
        ),
        SettingEntry(
            Defaults.ALERT_LOW_BATTERY_HYSTERESIS_PCT,
            R.string.set_alert_low_battery_hysteresis_pct,
            Measure.PERCENT,
        ),
        SettingEntry(
            Defaults.ALERT_UNKNOWN_PACE_SILENCE_SEC,
            R.string.set_alert_unknown_pace_silence_sec,
            Measure.SECONDS,
        ),
        SettingEntry(
            Defaults.ALERT_GATEWAY_DISCONNECTED_SEC,
            R.string.set_alert_gateway_disconnected_sec,
            Measure.SECONDS,
        ),
        SettingEntry(Defaults.ALERT_COOLDOWN_SEC, R.string.set_alert_cooldown_sec, Measure.SECONDS),
        SettingEntry(Defaults.ALERT_SPEED_THRESHOLD_KMH, R.string.set_alert_speed_threshold_kmh, Measure.SPEED),
        SettingEntry(Defaults.ALERT_SPEED_SUSTAINED_SEC, R.string.set_alert_speed_sustained_sec, Measure.SECONDS),
        SettingEntry(Defaults.ALERT_ZONE_RADIUS_M, R.string.set_alert_zone_radius_m, Measure.DISTANCE),
        SettingEntry(Defaults.ALERT_IMMOBILE_RADIUS_M, R.string.set_alert_immobile_radius_m, Measure.DISTANCE),
        SettingEntry(Defaults.ALERT_IMMOBILE_DURATION_MIN, R.string.set_alert_immobile_duration_min, Measure.MINUTES),
        SettingEntry(
            Defaults.ALERT_IMMOBILE_MIN_DISTANCE_FROM_USER_M,
            R.string.set_alert_immobile_min_distance_from_user_m,
            Measure.DISTANCE,
        ),
    )
