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
 */
internal enum class Tab(
    val graph: Route,
    val start: Route,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
) {
    MAP(Route.MapTab, Route.LiveMap, R.string.tab_map, DesignR.drawable.ic_map),
    ANIMALS(Route.SubjectsTab, Route.Subjects, R.string.tab_animals, DesignR.drawable.ic_animals),
    OUTINGS(Route.OutingsTab, Route.Outings, R.string.tab_outings, DesignR.drawable.ic_route),
    MORE(Route.MoreTab, Route.More, R.string.tab_more, DesignR.drawable.ic_more),
}

/** What is used at home and not in the field, in the order of the first outing. */
internal enum class MoreEntry(
    val route: Route,
    @StringRes val title: Int,
    @StringRes val summary: Int,
) {
    GATEWAYS(Route.Gateways, R.string.more_gateways, R.string.more_gateways_summary),
    OFFLINE_MAPS(Route.OfflineMaps, R.string.more_offline_maps, R.string.more_offline_maps_summary),
    ALERTS(Route.Alerts, R.string.more_alerts, R.string.more_alerts_summary),
    PLACES(Route.Places, R.string.more_places, R.string.more_places_summary),
    COLLAR(Route.SetUpCollar, R.string.more_collar, R.string.more_collar_summary),
    PROVISIONING(Route.Provisioning, R.string.more_provisioning, R.string.more_provisioning_summary),
    GROUP(Route.GroupChannel, R.string.more_group, R.string.more_group_summary),
    SHARE(Route.Share, R.string.more_share, R.string.more_share_summary),
    DIAGNOSTICS(Route.Diagnostics, R.string.more_diagnostics, R.string.more_diagnostics_summary),
    SETTINGS(Route.Settings, R.string.more_settings, R.string.more_settings_summary),
}
