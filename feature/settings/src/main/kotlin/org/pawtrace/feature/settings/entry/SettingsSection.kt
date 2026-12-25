package org.pawtrace.feature.settings.entry

import androidx.annotation.StringRes
import org.pawtrace.feature.settings.R

/** Each screen of settings, in the order in which the user finds them. */
enum class SettingsSection(
    @param:StringRes internal val title: Int,
    @param:StringRes internal val summary: Int,
    internal val entries: List<SettingEntry>,
) {
    APPEARANCE(R.string.section_appearance, R.string.section_appearance_summary, AppearanceEntries),
    CONNECTION(R.string.section_connection, R.string.section_connection_summary, ConnectionEntries),
    POSITIONS(R.string.section_positions, R.string.section_positions_summary, PositionsEntries),
    ALERTS(R.string.section_alerts, R.string.section_alerts_summary, AlertsEntries),
    OUTINGS(R.string.section_outings, R.string.section_outings_summary, OutingsEntries),
    SEARCH(R.string.section_search, R.string.section_search_summary, SearchEntries),
    MAPS(R.string.section_maps, R.string.section_maps_summary, MapsEntries),
    STORAGE(R.string.section_storage, R.string.section_storage_summary, StorageEntries),
    NODES(R.string.section_nodes, R.string.section_nodes_summary, NodesEntries),
    DEMO(R.string.section_demo, R.string.section_demo_summary, DemoEntries),
    ;

    /** What there is for this user. */
    internal fun entries(isAdvanced: Boolean): List<SettingEntry> = entries.filter { isAdvanced || it.isBasic }
}
