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
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.pawtrace.app.R
import org.pawtrace.app.alerts.AppPhoneSettings
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.SubjectId
import org.pawtrace.feature.alerts.AlertsLinks
import org.pawtrace.feature.diagnostics.DiagnosticsLinks
import org.pawtrace.feature.map.MapLinks
import org.pawtrace.feature.map.MapRequest
import org.pawtrace.feature.map.animal.AnimalLinks
import org.pawtrace.feature.map.places.PlacesLinks
import org.pawtrace.feature.outings.NewOutingLinks
import org.pawtrace.feature.outings.OutingsLinks
import org.pawtrace.feature.outings.ReplayLinks
import org.pawtrace.feature.outings.SummaryLinks
import org.pawtrace.feature.provisioning.collar.CollarSetupLinks
import org.pawtrace.feature.provisioning.group.GroupChannelLinks
import org.pawtrace.feature.provisioning.setup.NodeSetupLinks
import org.pawtrace.feature.settings.SettingsLinks
import org.pawtrace.feature.settings.entry.SettingsSection
import org.pawtrace.feature.share.hub.ShareLinks
import org.pawtrace.feature.share.join.JoinGroupLinks
import org.pawtrace.feature.subjects.edit.AnimalToEdit
import org.pawtrace.feature.subjects.list.SubjectsLinks

/**
 * The bottom bar and the screens that it opens (SDD §14.1). The features do not know each other: they
 * receive functions, and only this file knows where those lead.
 *
 * @param mapRequest what the map has to do now, because the user touched an alert.
 * @param onMapRequest asks for it from a screen of the app.
 */
@Composable
internal fun AppNavigation(
    mapRequest: MapRequest? = null,
    onMapRequest: (MapRequest) -> Unit = {},
    onMapRequestDone: () -> Unit = {},
    screens: FeatureScreens = FeatureScreens(),
) {
    val controller = rememberNavController()
    val current by controller.currentBackStackEntryAsState()
    val goBack: () -> Unit = { controller.popBackStack() }
    LaunchedEffect(mapRequest) { if (mapRequest != null) controller.openMap() }
    screens.crashNotice(controller::openReport)
    Scaffold(
        bottomBar = { TabBar(isSelected = { current?.destination.isIn(it) }, controller::select) },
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
                            onConnectionClick = controller::openGateways,
                            onOpenAnimal = { controller.open(Route.Animal(it.value)) },
                            onNavigate = { controller.open(Route.Navigate(it.value)) },
                            onAddSubject = controller::addSubject,
                            onOutingClick = { controller.open(Tab.OUTINGS) },
                            onNewOuting = controller::newOuting,
                            onOpenPlaces = controller::openPlaces,
                            request = mapRequest,
                            onRequestDone = onMapRequestDone,
                        ),
                    )
                }
                composable<Route.Animal> { entry ->
                    val id = entry.toRoute<Route.Animal>().id
                    screens.animal(
                        SubjectId(id),
                        AnimalLinks(
                            onNavigate = { controller.open(Route.Navigate(id)) },
                            onOpenOuting = { controller.open(Route.OutingSummary(it.value)) },
                            onClose = goBack,
                        ),
                    )
                }
                composable<Route.Navigate> { entry ->
                    screens.navigate(SubjectId(entry.toRoute<Route.Navigate>().id), goBack)
                }
            }
            subjects(screens, controller, goBack)
            outings(screens, controller, goBack)
            more(screens, controller, goBack) { onMapRequest(MapRequest(it)) }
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
            val route = entry.toRoute<Route.EditSubject>()
            val animal = AnimalToEdit(route.id?.let(::SubjectId), route.collar?.let(::NodeNum))
            screens.editSubject(animal, goBack) { controller.open(Route.SpeciesCatalogue) }
        }
        composable<Route.SpeciesCatalogue> { screens.species(goBack) }
        composable<Route.Groups> { screens.groups(goBack) }
        composable<Route.Archive> { screens.archive({ controller.open(Route.EditSubject(it.value)) }, goBack) }
        composable<Route.Nodes> { screens.nodes({ controller.open(Route.Node(it.value)) }, goBack) }
        composable<Route.Node> { entry ->
            val num = entry.toRoute<Route.Node>().num
            screens.node(NodeNum(num), goBack) { controller.open(Route.CollarAccess(num)) }
        }
        composable<Route.CollarAccess> { entry ->
            screens.collarAccess(NodeNum(entry.toRoute<Route.CollarAccess>().num), goBack)
        }
    }
}

private fun NavGraphBuilder.outings(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    navigation<Route.OutingsTab>(startDestination = Route.Outings) {
        composable<Route.Outings> {
            screens.outings(
                OutingsLinks(
                    onNew = { controller.open(Route.NewOuting) },
                    onOpen = { controller.open(Route.OutingSummary(it.value)) },
                    onShowMap = controller::openMap,
                ),
            )
        }
        composable<Route.NewOuting> {
            screens.newOuting(
                NewOutingLinks(
                    onBack = goBack,
                    onStarted = {
                        // The next time, the tab has to show the outing and not how to start it.
                        goBack()
                        controller.openMap()
                    },
                    onOpenGateways = controller::openGateways,
                    onOpenMaps = controller::openOfflineMaps,
                    onAddSubject = controller::addSubject,
                ),
            )
        }
        composable<Route.OutingSummary> { entry ->
            val id = entry.toRoute<Route.OutingSummary>().id
            screens.outingSummary(
                OutingId(id),
                SummaryLinks(
                    onClose = goBack,
                    onWalk = { controller.open(Route.OutingWalk(id, it?.value)) },
                    onReplay = { controller.open(Route.OutingReplay(id)) },
                    onEdit = { controller.open(Route.EditOuting(id)) },
                    onExport = { controller.open(Route.ExportOuting(id)) },
                    onShare = { controller.open(Route.OutingCard(id)) },
                ),
            )
        }
        composable<Route.OutingWalk> { entry ->
            val walk = entry.toRoute<Route.OutingWalk>()
            screens.outingWalk(OutingId(walk.outing), walk.subject?.let(::SubjectId), goBack)
        }
        composable<Route.OutingReplay> { entry ->
            val id = entry.toRoute<Route.OutingReplay>().id
            val links = ReplayLinks(goBack, onExport = { controller.open(Route.ExportOuting(id, it)) })
            screens.outingReplay(OutingId(id), links)
        }
        composable<Route.OutingCard> { entry ->
            screens.outingCard(OutingId(entry.toRoute<Route.OutingCard>().id), goBack)
        }
        composable<Route.EditOuting> { entry ->
            screens.editOuting(OutingId(entry.toRoute<Route.EditOuting>().id), goBack)
        }
        composable<Route.ExportOuting> { entry ->
            val export = entry.toRoute<Route.ExportOuting>()
            screens.exportTracks(OutingId(export.id), export.part, goBack)
        }
    }
}

/** What is prepared at home. */
private fun NavGraphBuilder.more(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
    onShowAnimal: (SubjectId) -> Unit,
) {
    navigation<Route.MoreTab>(startDestination = Route.More) {
        composable<Route.More> { MoreScreen(onOpen = { controller.open(it.route) }) }
        composable<Route.Gateways> { screens.gateways(goBack) }
        offlineMaps(screens, controller, goBack)
        alerts(screens, controller, goBack, onShowAnimal)
        places(screens, controller, goBack)
        provisioning(screens, controller, goBack)
        share(screens, controller, goBack)
        diagnostics(screens, controller, goBack)
        settings(screens, controller, goBack)
    }
}

private fun NavGraphBuilder.diagnostics(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Diagnostics> {
        val links = DiagnosticsLinks(goBack, { controller.open(Route.Report) }, { controller.open(Route.Packets) })
        screens.diagnostics(links)
    }
    composable<Route.Report> { screens.report(goBack) }
    composable<Route.Packets> { screens.packets(goBack) }
}

private fun NavGraphBuilder.settings(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Settings> {
        screens.settings(
            SettingsLinks(
                onBack = goBack,
                onOpenSection = { controller.open(Route.SettingsOf(it.name)) },
                onOpenProtocol = { controller.open(Route.Protocol) },
            ),
        )
    }
    composable<Route.SettingsOf> { entry ->
        screens.settingsOf(SettingsSection.valueOf(entry.toRoute<Route.SettingsOf>().section), goBack)
    }
    composable<Route.Protocol> { screens.protocol(goBack) }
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
        val id = entry.toRoute<Route.EditRule>().id?.let(::RuleId)
        screens.editRule(id, { controller.open(Route.EditZone()) }, goBack)
    }
    composable<Route.AlertLog> { screens.alertLog(goBack) }
}

private fun NavGraphBuilder.places(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Places> {
        screens.places(
            PlacesLinks(
                onBack = goBack,
                onOpenZone = { controller.open(Route.EditZone(it?.value)) },
                onOpenMarker = { controller.open(Route.EditMarker(it?.value)) },
            ),
        )
    }
    composable<Route.EditZone> { entry ->
        screens.editZone(entry.toRoute<Route.EditZone>().id?.let(::GeofenceId), goBack)
    }
    composable<Route.EditMarker> { entry ->
        screens.editMarker(entry.toRoute<Route.EditMarker>().id?.let(::MarkerId), goBack)
    }
}

private fun NavGraphBuilder.provisioning(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Provisioning> {
        screens.nodeSetup(
            NodeSetupLinks(
                onBack = goBack,
                onOpenGateways = controller::openGateways,
                onOpenGroup = { controller.open(Route.GroupChannel) },
                onEditTemplate = { controller.open(Route.EditTemplate(it.name)) },
            ),
        )
    }
    composable<Route.SetUpCollar> {
        screens.collarSetup(
            CollarSetupLinks(
                onBack = goBack,
                onOpenGateways = controller::openGateways,
                onOpenGroup = { controller.open(Route.GroupChannel) },
                onOpenSetup = { controller.open(Route.Provisioning) },
                onNewAnimal = { controller.open(Route.EditSubject(collar = it.value)) },
                onOpenNode = { controller.open(Route.Node(it.value)) },
            ),
        )
    }
    composable<Route.GroupChannel> {
        screens.groupChannel(
            GroupChannelLinks(
                onBack = goBack,
                onOpenSetup = { controller.returnTo(Route.Provisioning) },
                onShare = { controller.open(Route.ShareGroup) },
                onJoin = { controller.open(Route.JoinGroup) },
            ),
        )
    }
    composable<Route.EditTemplate> { entry ->
        screens.editTemplate(NodeTemplate.valueOf(entry.toRoute<Route.EditTemplate>().template), goBack)
    }
}

/** What goes to other phones and to other programs, and what comes from them. */
private fun NavGraphBuilder.share(
    screens: FeatureScreens,
    controller: NavController,
    goBack: () -> Unit,
) {
    composable<Route.Share> {
        screens.share(
            ShareLinks(
                onShareGroup = { controller.open(Route.ShareGroup) },
                onJoinGroup = { controller.open(Route.JoinGroup) },
                onExport = { controller.open(Route.ExportAnimal) },
                onBackUp = { controller.open(Route.SaveBackup) },
                onRestore = { controller.open(Route.RestoreBackup) },
                onBack = goBack,
            ),
        )
    }
    composable<Route.ShareGroup> { screens.shareGroup({ controller.returnTo(Route.GroupChannel) }, goBack) }
    composable<Route.JoinGroup> {
        screens.joinGroup(JoinGroupLinks(goBack, onOpenSetup = { controller.returnTo(Route.Provisioning) }))
    }
    composable<Route.ExportAnimal> { screens.exportTracks(null, null, goBack) }
    composable<Route.SaveBackup> { screens.saveBackup(goBack) }
    composable<Route.RestoreBackup> { screens.restoreBackup(goBack) }
}
