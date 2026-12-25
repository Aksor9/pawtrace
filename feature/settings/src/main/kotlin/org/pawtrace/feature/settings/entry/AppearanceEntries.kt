package org.pawtrace.feature.settings.entry

import org.pawtrace.core.designsystem.format.Measure
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.feature.settings.R

internal val AppearanceEntries =
    listOf(
        SettingEntry(Defaults.UI_UNITS, R.string.set_ui_units, isBasic = true),
        SettingEntry(Defaults.UI_COORDINATE_FORMAT, R.string.set_ui_coordinate_format, isBasic = true),
        SettingEntry(Defaults.UI_THEME, R.string.set_ui_theme, isBasic = true),
        SettingEntry(Defaults.UI_LANGUAGE, R.string.set_ui_language, isBasic = true),
        SettingEntry(
            Defaults.UI_KEEP_SCREEN_ON,
            R.string.set_ui_keep_screen_on,
            isBasic = true,
            help = R.string.set_ui_keep_screen_on_help,
        ),
        SettingEntry(
            Defaults.UI_DOMINANT_HAND,
            R.string.set_ui_dominant_hand,
            isBasic = true,
            help = R.string.set_ui_dominant_hand_help,
        ),
        SettingEntry(Defaults.UI_MAP_BASE, R.string.set_ui_map_base),
        SettingEntry(Defaults.UI_MAP_RELIEF, R.string.set_ui_map_relief),
        SettingEntry(Defaults.UI_MAP_TRACKS, R.string.set_ui_map_tracks),
        SettingEntry(Defaults.UI_MAP_ZONES, R.string.set_ui_map_zones),
        SettingEntry(Defaults.UI_MAP_MARKERS, R.string.set_ui_map_markers),
        SettingEntry(Defaults.UI_MAP_NODES, R.string.set_ui_map_nodes),
        SettingEntry(Defaults.UI_NODES_HEARD_WITHIN_MIN, R.string.set_ui_nodes_heard_within_min, Measure.MINUTES),
        SettingEntry(Defaults.UI_REPLAY_SPEED, R.string.set_ui_replay_speed, Measure.TIMES),
    )
