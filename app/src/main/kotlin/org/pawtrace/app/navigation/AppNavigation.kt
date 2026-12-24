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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import androidx.navigation.toRoute
import org.pawtrace.app.BuildConfig
import org.pawtrace.app.R
import org.pawtrace.app.alerts.AppPhoneSettings
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.alerts.AlertsLinks
import org.pawtrace.feature.map.MapLinks
import org.pawtrace.feature.subjects.list.SubjectsLinks

/**
 * The bottom bar and the screens that it opens (SDD §14.1). The features do not know each other: they
 * receive functions, and only this file knows where those lead.
 *
 * @param animalToShow where the map has to go now, because the user touched an alert.
 * @param onShowAnimal asks for it from a screen of the app.
 * @param showsUnfinished whether the screens that are not built yet can be opened.
 */
@Composable
internal fun AppNavigation(
    animalToShow: SubjectId? = null,
    onShowAnimal: (SubjectId) -> Unit = {},
    onAnimalShown: () -> Unit = {},
    showsUnfinished: Boolean = BuildConfig.DEBUG,
    screens: FeatureScreens = FeatureScreens(),
) {
    val controller = rememberNavController()
    val current by controller.currentBackStackEntryAsState()
    val tabs = Tab.entries.filter { it.isReady || showsUnfinished }
    val entries = MoreEntry.entries.filter { it.isReady || showsUnfinished }
    val goBack: () -> Unit = { controller.popBackStack() }
    val openGateways = {
        controller.open(Tab.MORE)
        controller.open(Route.Gateways)
    }
    val addSubject = {
        controller.open(Tab.ANIMALS)
        controller.open(Route.EditSubject())
    }
    LaunchedEffect(animalToShow) { if (animalToShow != null) controller.open(Tab.MAP) }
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
                composable<Route.LiveMap> {
                    screens.map(
                        MapLinks(
                            onConnectionClick = openGateways.takeIf { MoreEntry.GATEWAYS in entries },
                            onAddSubject = addSubject,
                            subjectToShow = animalToShow,
                            onSubjectShown = onAnimalShown,
                        ),
                    )
                }
            }
            subjects(screens, controller, goBack)
            navigation<Route.OutingsTab>(startDestination = Route.Outings) {
                comingSoon<Route.Outings>(R.string.tab_outings)
            }
            navigation<Route.MoreTab>(startDestination = Route.More) {
                composable<Route.More> { MoreScreen(entries, onOpen = { controller.open(it.route) }) }
                composable<Route.Gateways> { screens.gateways(goBack) }
                offlineMaps(screens, controller, goBack)
                alerts(screens, controller, goBack, onShowAnimal)
                comingSoon<Route.Provisioning>(R.string.more_provisioning, goBack)
                comingSoon<Route.Share>(R.string.more_share, goBack)
                composable<Route.Diagnostics> { screens.diagnostics(goBack) }
                comingSoon<Route.Settings>(R.string.more_settings, goBack)
            }
        }
    }
}

/** The animals, what they are and what they wear. */
private fun NavGraphBuilder.subjects(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    navigation<Route.SubjectsTab>(startDestination = Route.Subjects) {
        composable<Route.Subjects> {
            screens.subjects(
                SubjectsLinks(
                    onOpen = { id -> controller.open(Route.EditSubject(id?.value)) },
                    onOpenNodes = { controller.open(Route.Nodes) },
                    onOpenGroups = { controller.open(Route.Groups) },
                    onOpenArchive = { controller.open(Route.Archive) },
                ),
            )
        }
        composable<Route.EditSubject> { entry ->
            val id = entry.toRoute<Route.EditSubject>().id
            screens.editSubject(id?.let(::SubjectId), goBack) { controller.open(Route.SpeciesCatalogue) }
        }
        composable<Route.SpeciesCatalogue> { screens.species(goBack) }
        composable<Route.Groups> { screens.groups(goBack) }
        composable<Route.Archive> { screens.archive({ controller.open(Route.EditSubject(it.value)) }, goBack) }
        composable<Route.Nodes> { screens.nodes({ controller.open(Route.Node(it.value)) }, goBack) }
        composable<Route.Node> { entry -> screens.node(NodeNum(entry.toRoute<Route.Node>().num), goBack) }
    }
}

private fun NavGraphBuilder.offlineMaps(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.OfflineMaps> { screens.offlineMaps({ controller.open(Route.DownloadMap) }, goBack) }
    composable<Route.DownloadMap> { screens.downloadMap(goBack) { controller.open(Route.AddMapSource) } }
    composable<Route.AddMapSource> { screens.addMapSource(goBack) }
}

private fun NavGraphBuilder.alerts(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
    onShowAnimal: (SubjectId) -> Unit,
) {
    composable<Route.Alerts> {
        val context = LocalContext.current
        screens.alerts(
            AlertsLinks(
                onBack = goBack,
                onOpenRule = { controller.open(Route.EditRule(it?.value)) },
                onOpenLog = { controller.open(Route.AlertLog) },
                onShowOnMap = onShowAnimal,
                phone = remember(context) { AppPhoneSettings(context) },
            ),
        )
    }
    composable<Route.EditRule> { entry ->
        screens.editRule(entry.toRoute<Route.EditRule>().id?.let(::RuleId), goBack)
    }
    composable<Route.AlertLog> { screens.alertLog(goBack) }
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
