package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val StorageEntries =
    listOf(
        SettingEntry(
            Defaults.RETENTION_POSITIONS_OUTSIDE_OUTINGS_DAYS,
            R.string.set_retention_positions_outside_outings_days,
            Measure.DAYS,
            isBasic = true,
            help = R.string.set_retention_positions_outside_outings_days_help,
        ),
        SettingEntry(
            Defaults.RETENTION_TELEMETRY_DAYS,
            R.string.set_retention_telemetry_days,
            Measure.DAYS,
            isBasic = true,
        ),
        SettingEntry(
            Defaults.RETENTION_ALERTS_DAYS,
            R.string.set_retention_alerts_days,
            Measure.DAYS,
            isBasic = true,
            help = R.string.set_retention_alerts_days_help,
        ),
        SettingEntry(Defaults.RETENTION_COMMAND_LOG_DAYS, R.string.set_retention_command_log_days, Measure.DAYS),
        SettingEntry(
            Defaults.RETENTION_UNASSIGNED_NODES_HOURS,
            R.string.set_retention_unassigned_nodes_hours,
            Measure.HOURS,
        ),
        SettingEntry(Defaults.RETENTION_PACKET_LOG_MAX, R.string.set_retention_packet_log_max),
        SettingEntry(Defaults.RETENTION_EVENT_LOG_MAX, R.string.set_retention_event_log_max),
    )
