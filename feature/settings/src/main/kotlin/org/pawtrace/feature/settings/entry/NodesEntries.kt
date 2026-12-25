package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R
import org.pawtrace.core.designsystem.R as DesignR

internal val NodesEntries =
    listOf(
        SettingEntry(Defaults.PRV_NODE_BLUETOOTH, R.string.set_prv_node_bluetooth),
        SettingEntry(Defaults.PRV_NETWORK_MODE, R.string.set_prv_network_mode),
        SettingEntry(Defaults.PRV_SHARED_PRESET, R.string.set_prv_shared_preset),
        SettingEntry(Defaults.PRV_ISOLATED_PRESET, R.string.set_prv_isolated_preset),
        SettingEntry(Defaults.PRV_CHECK_TIMEOUT_SEC, R.string.set_prv_check_timeout_sec, Measure.SECONDS),
        SettingEntry(Defaults.TPL_TRACKER_FIELDS, R.string.set_tpl_fields, group = R.string.group_trackers),
        SettingEntry(Defaults.TPL_TRACKER_ROLE, DesignR.string.field_role, group = R.string.group_trackers),
        SettingEntry(
            Defaults.TPL_TRACKER_POSITION_BROADCAST_SECS,
            DesignR.string.field_position,
            Measure.SECONDS,
            group = R.string.group_trackers,
        ),
        SettingEntry(
            Defaults.TPL_TRACKER_GPS_UPDATE_INTERVAL_SECS,
            DesignR.string.field_gps,
            Measure.SECONDS,
            group = R.string.group_trackers,
        ),
        SettingEntry(Defaults.TPL_TRACKER_SMART_BROADCAST, DesignR.string.field_smart, group = R.string.group_trackers),
        SettingEntry(Defaults.TPL_TRACKER_POSITION_FLAGS, DesignR.string.field_flags, group = R.string.group_trackers),
        SettingEntry(
            Defaults.TPL_TRACKER_POSITION_PRECISION_BITS,
            R.string.set_tpl_precision,
            Measure.BITS,
            group = R.string.group_trackers,
        ),
        SettingEntry(
            Defaults.TPL_TRACKER_DEVICE_TELEMETRY_SECS,
            DesignR.string.field_telemetry,
            Measure.SECONDS,
            group = R.string.group_trackers,
        ),
        SettingEntry(
            Defaults.TPL_TRACKER_EXTERNAL_NOTIFICATION_BELL,
            DesignR.string.field_bell,
            group = R.string.group_trackers,
        ),
        SettingEntry(Defaults.TPL_GATEWAY_FIELDS, R.string.set_tpl_fields, group = R.string.group_gateway),
        SettingEntry(Defaults.TPL_GATEWAY_ROLE, DesignR.string.field_role, group = R.string.group_gateway),
        SettingEntry(
            Defaults.TPL_GATEWAY_POSITION_BROADCAST_SECS,
            DesignR.string.field_position,
            Measure.SECONDS,
            group = R.string.group_gateway,
        ),
        SettingEntry(
            Defaults.TPL_GATEWAY_GPS_UPDATE_INTERVAL_SECS,
            DesignR.string.field_gps,
            Measure.SECONDS,
            group = R.string.group_gateway,
        ),
        SettingEntry(Defaults.TPL_GATEWAY_POSITION_FLAGS, DesignR.string.field_flags, group = R.string.group_gateway),
        SettingEntry(Defaults.TPL_REPEATER_FIELDS, R.string.set_tpl_fields, group = R.string.group_repeaters),
        SettingEntry(Defaults.TPL_REPEATER_ROLE, DesignR.string.field_role, group = R.string.group_repeaters),
        SettingEntry(
            Defaults.TPL_REPEATER_POSITION_BROADCAST_SECS,
            DesignR.string.field_position,
            Measure.SECONDS,
            group = R.string.group_repeaters,
        ),
        SettingEntry(
            Defaults.TPL_REPEATER_GPS_UPDATE_INTERVAL_SECS,
            DesignR.string.field_gps,
            Measure.SECONDS,
            group = R.string.group_repeaters,
        ),
        SettingEntry(
            Defaults.TPL_REPEATER_DEVICE_TELEMETRY_SECS,
            DesignR.string.field_telemetry,
            Measure.SECONDS,
            group = R.string.group_repeaters,
        ),
    )
