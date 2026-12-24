package org.pawtrace.app.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import org.pawtrace.app.BuildConfig
import org.pawtrace.app.R
import org.pawtrace.feature.map.MapRoute

/**
 * The bottom bar and the screens that it opens (SDD §14.1). The features do not know each other: they
 * receive functions, and only this file knows where those lead.
 *
 * @param showsUnfinished whether the screens that are not built yet can be opened.
 * @param map is the main screen. It receives what the state of the connection opens, if there is anything.
 */
@Composable
internal fun AppNavigation(
    showsUnfinished: Boolean = BuildConfig.DEBUG,
    map: @Composable (onConnectionClick: (() -> Unit)?) -> Unit = { MapRoute(onConnectionClick = it) },
) {
    val controller = rememberNavController()
    val current by controller.currentBackStackEntryAsState()
    val tabs = Tab.entries.filter { it.isReady || showsUnfinished }
    val entries = MoreEntry.entries.filter { it.isReady || showsUnfinished }
    val openGateways = {
        controller.open(Tab.MORE)
        controller.open(Route.Gateways)
    }
    Scaffold(
        bottomBar = {
            // A bar with a single place to go to would only take room from the map.
            if (tabs.size > 1) TabBar(tabs, isSelected = { current?.destination.isIn(it) }, controller::select)
        },
        contentWindowInsets =
            ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) { padding ->
        NavHost(
            controller,
            startDestination = Route.MapTab,
            Modifier.padding(padding).consumeWindowInsets(padding),
            // The map draws on its own surface, which cannot fade with the rest.
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            navigation<Route.MapTab>(startDestination = Route.LiveMap) {
                composable<Route.LiveMap> { map(openGateways.takeIf { MoreEntry.GATEWAYS in entries }) }
            }
            navigation<Route.SubjectsTab>(startDestination = Route.Subjects) {
                comingSoon<Route.Subjects>(R.string.tab_animals)
            }
            navigation<Route.OutingsTab>(startDestination = Route.Outings) {
                comingSoon<Route.Outings>(R.string.tab_outings)
            }
            navigation<Route.MoreTab>(startDestination = Route.More) {
                composable<Route.More> { MoreScreen(entries, onOpen = { controller.open(it.route) }) }
                val goBack: () -> Unit = { controller.popBackStack() }
                comingSoon<Route.Gateways>(R.string.more_gateways, goBack)
                comingSoon<Route.OfflineMaps>(R.string.more_offline_maps, goBack)
                comingSoon<Route.Alerts>(R.string.more_alerts, goBack)
                comingSoon<Route.Provisioning>(R.string.more_provisioning, goBack)
                comingSoon<Route.Share>(R.string.more_share, goBack)
                comingSoon<Route.Diagnostics>(R.string.more_diagnostics, goBack)
                comingSoon<Route.Settings>(R.string.more_settings, goBack)
            }
        }
    }
}

private inline fun <reified T : Route> NavGraphBuilder.comingSoon(
    @StringRes title: Int,
    noinline onBack: (() -> Unit)? = null,
) = composable<T> { ComingSoon(stringResource(title), onBack) }

private fun NavDestination?.isIn(tab: Tab): Boolean = this?.hierarchy.orEmpty().any { it.hasRoute(tab.graph::class) }

/** Touching the tab that is already open goes back to its first screen, as in any other app. */
private fun NavController.select(tab: Tab) {
    if (currentDestination.isIn(tab)) popBackStack(tab.start, inclusive = false) else open(tab)
}

/** Each tab comes back as the user left it, and going back from any of them leads to the map. */
private fun NavController.open(tab: Tab) =
    navigate(tab.graph) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

/** Touching twice opens the screen once. */
private fun NavController.open(route: Route) = navigate(route) { launchSingleTop = true }
