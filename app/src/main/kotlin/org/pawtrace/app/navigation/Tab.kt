package org.pawtrace.app.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.pawtrace.app.R
import org.pawtrace.core.designsystem.R as DesignR

/**
 * What the bottom bar offers (SDD §14.1).
 *
 * @property graph holds the screens that were opened from the tab, so that it remembers them.
 * @property start is the first screen of the tab.
 * @property isReady becomes true with the task that builds the screen. Until then, only debug builds show it.
 */
internal enum class Tab(
    val graph: Route,
    val start: Route,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
    val isReady: Boolean,
) {
    MAP(Route.MapTab, Route.LiveMap, R.string.tab_map, DesignR.drawable.ic_map, isReady = true),
    ANIMALS(Route.SubjectsTab, Route.Subjects, R.string.tab_animals, DesignR.drawable.ic_animals, isReady = true),
    OUTINGS(Route.OutingsTab, Route.Outings, R.string.tab_outings, DesignR.drawable.ic_route, isReady = true),
    MORE(
        Route.MoreTab,
        Route.More,
        R.string.tab_more,
        DesignR.drawable.ic_more,
        isReady = MoreEntry.entries.any { it.isReady },
    ),
}

/** What is used at home and not in the field, in the order of the first outing. */
internal enum class MoreEntry(
    val route: Route,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val isReady: Boolean,
) {
    GATEWAYS(Route.Gateways, R.string.more_gateways, R.string.more_gateways_summary, isReady = true),
    OFFLINE_MAPS(Route.OfflineMaps, R.string.more_offline_maps, R.string.more_offline_maps_summary, isReady = true),
    ALERTS(Route.Alerts, R.string.more_alerts, R.string.more_alerts_summary, isReady = true),
    PLACES(Route.Places, R.string.more_places, R.string.more_places_summary, isReady = true),
    COLLAR(Route.SetUpCollar, R.string.more_collar, R.string.more_collar_summary, isReady = true),
    PROVISIONING(Route.Provisioning, R.string.more_provisioning, R.string.more_provisioning_summary, isReady = true),
    GROUP(Route.GroupChannel, R.string.more_group, R.string.more_group_summary, isReady = true),
    SHARE(Route.Share, R.string.more_share, R.string.more_share_summary, isReady = false),
    DIAGNOSTICS(Route.Diagnostics, R.string.more_diagnostics, R.string.more_diagnostics_summary, isReady = false),
    SETTINGS(Route.Settings, R.string.more_settings, R.string.more_settings_summary, isReady = false),
}
