package org.pawtrace.app.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination

internal fun NavDestination?.isIn(tab: Tab): Boolean = this?.hierarchy.orEmpty().any { it.hasRoute(tab.graph::class) }

/** Touching the tab that is already open goes back to its first screen, as in any other app. */
internal fun NavController.select(tab: Tab) {
    if (currentDestination.isIn(tab)) popBackStack(tab.start, inclusive = false) else open(tab)
}

/** Each tab comes back as the user left it, and going back from any of them leads to the map. */
internal fun NavController.open(tab: Tab) =
    navigate(tab.graph) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

/** Touching twice opens the screen once. */
internal fun NavController.open(route: Route) = navigate(route) { launchSingleTop = true }

/** Who comes from there goes back, instead of having it twice. */
internal inline fun <reified T : Route> NavController.returnTo(route: T) {
    if (!popBackStack<T>(inclusive = false)) open(route)
}

/** The map itself, although there was something open over it. */
internal fun NavController.openMap() {
    open(Tab.MAP)
    popBackStack(Route.LiveMap, inclusive = false)
}
