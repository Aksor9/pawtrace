package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val ConnectionEntries =
    listOf(
        SettingEntry(
            Defaults.CONN_KEEP_SERVICE_OUTSIDE_OUTINGS,
            R.string.set_conn_keep_service_outside_outings,
            isBasic = true,
            help = R.string.set_conn_keep_service_outside_outings_help,
        ),
        SettingEntry(Defaults.LOC_USE_GATEWAY_GPS, R.string.set_loc_use_gateway_gps, isBasic = true),
        SettingEntry(Defaults.LOC_MAP_INTERVAL_SEC, R.string.set_loc_map_interval_sec, Measure.SECONDS, isBasic = true),
        SettingEntry(Defaults.LOC_NAVIGATION_INTERVAL_SEC, R.string.set_loc_navigation_interval_sec, Measure.SECONDS),
        SettingEntry(Defaults.CONN_SCAN_TIMEOUT_SEC, R.string.set_conn_scan_timeout_sec, Measure.SECONDS),
        SettingEntry(
            Defaults.CONN_RECONNECT_MIN_DELAY_MS,
            R.string.set_conn_reconnect_min_delay_ms,
            Measure.MILLISECONDS,
        ),
        SettingEntry(
            Defaults.CONN_RECONNECT_MAX_DELAY_MS,
            R.string.set_conn_reconnect_max_delay_ms,
            Measure.MILLISECONDS,
        ),
        SettingEntry(Defaults.CONN_RECONNECT_FACTOR, R.string.set_conn_reconnect_factor, Measure.TIMES),
        SettingEntry(Defaults.CONN_RECONNECT_JITTER, R.string.set_conn_reconnect_jitter),
    )
