package org.pawtrace.app.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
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
import org.pawtrace.feature.subjects.edit.AnimalToEdit
import org.pawtrace.feature.subjects.list.SubjectsLinks
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    class Screen : ViewModel()

    private val restoration = StateRestorationTester(compose)
    private val screens = mutableSetOf<Screen>()

    private var request by mutableStateOf<MapRequest?>(null)
    private var hasFailed by mutableStateOf(false)

    private fun show() =
        restoration.setContent {
            PawTraceTheme {
                AppNavigation(
                    request,
                    onMapRequest = { request = it },
                    onMapRequestDone = { request = null },
                    FeatureScreens(
                        map = { Map(it) },
                        animal = { id, links -> Sheet(id, links) },
                        navigate = { id, onClose -> Button(onClose) { Text("Way to ${id.value}") } },
                        subjects = { Animals(it) },
                        editSubject = { animal, onClose, onEditSpecies -> EditAnimal(animal, onClose, onEditSpecies) },
                        species = { Button(it) { Text("Leave the species") } },
                        groups = { Button(it) { Text("Leave the groups") } },
                        archive = { onOpen, _ -> Button({ onOpen(SubjectId("kira")) }) { Text("Kira") } },
                        nodes = { onOpen, _ -> Button({ onOpen(NodeNum(7)) }) { Text("A node") } },
                        node = { num, onBack, onOpenAccess ->
                            Column {
                                Button(onBack) { Text("Node ${num.value}") }
                                Button(onOpenAccess) { Text("Who can change it") }
                            }
                        },
                        collarAccess = { num, onBack -> Button(onBack) { Text("Access of ${num.value}") } },
                        alerts = { Alerts(it) },
                        editRule = { id, onNewZone, onClose -> EditRule(id, onNewZone, onClose) },
                        places = { Places(it) },
                        editZone = { id, onClose -> Button(onClose) { Text("Zone ${id?.value ?: "to draw"}") } },
                        editMarker = { id, onClose -> Button(onClose) { Text("Marker ${id?.value ?: "to put"}") } },
                        alertLog = { Button(it) { Text("Leave the log") } },
                        gateways = { Button(it) { Text("Leave the gateways") } },
                        offlineMaps = { _, onBack -> Button(onBack) { Text("Leave the maps") } },
                        outings = { Outings(it) },
                        newOuting = { NewOuting(it) },
                        outingSummary = { id, links -> Summary(id, links) },
                        outingWalk = { outing, subject, onBack ->
                            Button(onBack) { Text("Way of ${subject?.value ?: "the user"} in ${outing.value}") }
                        },
                        outingReplay = { id, links -> Replay(id, links) },
                        outingCard = { id, onBack -> Button(onBack) { Text("Image of ${id.value}") } },
                        editOuting = { id, onClose -> Button(onClose) { Text("Edit ${id.value}") } },
                        nodeSetup = { NodeSetup(it) },
                        collarSetup = { CollarSetup(it) },
                        groupChannel = { Group(it) },
                        shareGroup = { onOpenGroup, _ -> Button(onOpenGroup) { Text("Create it first") } },
                        joinGroup = { Button(it.onOpenSetup) { Text("Set up my node") } },
                        share = { Share(it) },
                        exportTracks = { outing, part, onBack ->
                            val what = listOfNotNull(outing?.value ?: "an animal", part)
                            Button(onBack) { Text("Export ${what.joinToString(" from ")}") }
                        },
                        saveBackup = { Button(it) { Text("Save it") } },
                        restoreBackup = { Button(it) { Text("Restore it") } },
                        editTemplate = { template, onBack -> Button(onBack) { Text("Template ${template.name}") } },
                        diagnostics = { Diagnostics(it) },
                        report = { Button(it) { Text("Leave the report") } },
                        packets = { Button(it) { Text("Leave the packets") } },
                        settings = { Settings(it) },
                        settingsOf = { section, onBack -> Button(onBack) { Text("Leave ${section.name}") } },
                        protocol = { Button(it) { Text("Leave the protocol") } },
                        crashNotice = { if (hasFailed) CrashNotice(it) },
                    ),
                )
            }
        }

    @Composable
    private fun Map(links: MapLinks) {
        screens += viewModel<Screen>()
        var touches by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Button({ touches++ }) { Text("Touched $touches") }
            links.onConnectionClick?.let { Button(it) { Text("Connected") } }
            Row {
                Button({ links.onOpenAnimal(SubjectId("luna")) }) { Text("Luna") }
                Button({ links.onNavigate(SubjectId("kira")) }) { Text("Go to Kira") }
            }
            Button(links.onAddSubject) { Text("Add from the map") }
            Button(links.onOutingClick) { Text("Active outing") }
            Button(links.onNewOuting) { Text("Leave now") }
            Button(links.onOpenPlaces) { Text("My places") }
            links.request?.let { Button(links.onRequestDone) { Text("Show ${it.subject.value}") } }
        }
    }

    @Composable
    private fun Sheet(
        id: SubjectId,
        links: AnimalLinks,
    ) = Column {
        Button(links.onClose) { Text("Sheet of ${id.value}") }
        Button(links.onNavigate) { Text("Go") }
        Button({ links.onOpenOuting(OutingId("ordesa")) }) { Text("Its record") }
    }

    @Composable
    private fun Animals(links: SubjectsLinks) =
        Column {
            Button({ links.onOpen(null) }) { Text("Add") }
            Button({ links.onOpen(SubjectId("nala")) }) { Text("Nala") }
            Button(links.onOpenNodes) { Text("Nodes") }
            Button(links.onOpenGroups) { Text("Groups") }
            Button(links.onOpenArchive) { Text("Archive") }
        }

    @Composable
    private fun EditAnimal(
        animal: AnimalToEdit,
        onClose: () -> Unit,
        onEditSpecies: () -> Unit,
    ) = Column {
        Text("Editing ${animal.id?.value ?: "a new one"}")
        animal.collar?.let { Text("With the collar ${it.value}") }
        Button(onClose) { Text("Close") }
        Button(onEditSpecies) { Text("Species") }
    }

    @Composable
    private fun Alerts(links: AlertsLinks) =
        Column {
            Button({ links.onOpenRule(null) }) { Text("Add a rule") }
            Button({ links.onOpenRule(RuleId("leash")) }) { Text("Leash") }
            Button(links.onOpenLog) { Text("Log") }
            Button({ links.onShowOnMap(SubjectId("nala")) }) { Text("Where is Nala") }
        }

    @Composable
    private fun EditRule(
        id: RuleId?,
        onNewZone: () -> Unit,
        onClose: () -> Unit,
    ) = Column {
        Button(onClose) { Text("Rule ${id?.value ?: "without name"}") }
        Button(onNewZone) { Text("Draw a zone") }
    }

    @Composable
    private fun Places(links: PlacesLinks) =
        Column {
            Button({ links.onOpenZone(null) }) { Text("Add a zone") }
            Button({ links.onOpenZone(GeofenceId("farm")) }) { Text("Farm") }
            Button({ links.onOpenMarker(null) }) { Text("Add a marker") }
            Button({ links.onOpenMarker(MarkerId("car")) }) { Text("Car") }
        }

    @Composable
    private fun NodeSetup(links: NodeSetupLinks) =
        Column {
            Button(links.onOpenGateways) { Text("Another node") }
            Button({ links.onEditTemplate(NodeTemplate.REPEATER) }) { Text("Edit it") }
        }

    @Composable
    private fun CollarSetup(links: CollarSetupLinks) =
        Column {
            Button(links.onOpenSetup) { Text("Set up my node") }
            Button({ links.onNewAnimal(NodeNum(7)) }) { Text("Another animal") }
            Button({ links.onOpenNode(NodeNum(7)) }) { Text("One of mine") }
        }

    @Composable
    private fun Group(links: GroupChannelLinks) =
        Column {
            Button(links.onShare) { Text("Share it") }
            Button(links.onJoin) { Text("Join another one") }
        }

    @Composable
    private fun Outings(links: OutingsLinks) =
        Column {
            Button(links.onNew) { Text("Prepare one") }
            Button({ links.onOpen(OutingId("ordesa")) }) { Text("Ordesa") }
            Button(links.onShowMap) { Text("To the map") }
        }

    @Composable
    private fun Summary(
        id: OutingId,
        links: SummaryLinks,
    ) = Column {
        Button(links.onClose) { Text("Summary ${id.value}") }
        Button({ links.onWalk(SubjectId("luna")) }) { Text("The way of Luna") }
        Button({ links.onWalk(null) }) { Text("My way") }
        Button(links.onEdit) { Text("Change it") }
        Button(links.onReplay) { Text("See it again") }
        Button(links.onExport) { Text("Its positions") }
        Button(links.onShare) { Text("Its image") }
    }

    @Composable
    private fun Replay(
        id: OutingId,
        links: ReplayLinks,
    ) = Column {
        val start = Instant.parse("2026-01-01T10:00:00Z")
        Button(links.onClose) { Text("Replay of ${id.value}") }
        Button({ links.onExport(null) }) { Text("All its positions") }
        Button({ links.onExport(start..start + 1.hours) }) { Text("Those of an hour") }
    }

    @Composable
    private fun Share(links: ShareLinks) =
        Column {
            Button(links.onShareGroup) { Text("Give my group") }
            Button(links.onJoinGroup) { Text("Take a group") }
            Button(links.onExport) { Text("Where it has been") }
            Button(links.onBackUp) { Text("Back up") }
            Button(links.onRestore) { Text("Restore") }
        }

    @Composable
    private fun Diagnostics(links: DiagnosticsLinks) =
        Column {
            Button(links.onBack) { Text("Leave the diagnostics") }
            Button(links.onOpenReport) { Text("Ask for help") }
            Button(links.onOpenPackets) { Text("What the radio hears") }
        }

    /** Over everything else, as the real one. */
    @Composable
    private fun CrashNotice(onOpenReport: () -> Unit) =
        Dialog(onDismissRequest = {}) {
            Button({
                hasFailed = false
                onOpenReport()
            }) { Text("What happened") }
        }

    @Composable
    private fun NewOuting(links: NewOutingLinks) =
        Column {
            Button(links.onBack) { Text("Not today") }
            Button(links.onStarted) { Text("Go out") }
            Button(links.onOpenGateways) { Text("No node") }
            Button(links.onOpenMaps) { Text("No maps") }
            Button(links.onAddSubject) { Text("No animals") }
        }

    @Composable
    private fun Settings(links: SettingsLinks) =
        Column {
            Button(links.onBack) { Text("Leave the settings") }
            Button({ links.onOpenSection(SettingsSection.ALERTS) }) { Text("Settings of the alerts") }
            Button(links.onOpenProtocol) { Text("How it talks to the nodes") }
        }

    private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable())

    private fun goBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun `each tab comes back as the user left it`() {
        show()
        tab("Map").assertIsSelected()
        compose.onNodeWithText("Touched 0").performClick()
        tab("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.onNodeWithText("Leave the settings").assertIsDisplayed()

        tab("Map").performClick()
        compose.onNodeWithText("Touched 1").assertIsDisplayed()
        assertEquals(1, screens.size, "The map keeps its view model")

        tab("More").performClick()
        compose.onNodeWithText("Leave the settings").assertIsDisplayed()
        tab("More").assertIsSelected()
    }

    @Test
    fun `the place of the user survives the end of the process`() {
        show()
        compose.onNodeWithText("Touched 0").performClick()
        tab("Outings").performClick()
        restoration.emulateSavedInstanceStateRestore()
        tab("Outings").assertIsSelected()
        tab("Map").performClick()
        compose.onNodeWithText("Touched 1").assertIsDisplayed()
    }

    @Test
    fun `touching the open tab goes back to its first screen`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Share and backups").performScrollTo().performClick()
        compose.onNodeWithText("Back up").performClick()
        compose.onNodeWithText("Save it").assertIsDisplayed()
        tab("More").performClick()
        compose.onNodeWithText("Gateways").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save it").assertDoesNotExist()
    }

    @Test
    fun `the state of the connection opens the gateways, and going back leads to the map`() {
        show()
        compose.onNodeWithText("Connected").performClick()
        tab("More").assertIsSelected()
        compose.onNodeWithText("Leave the gateways").performClick()
        compose.onNodeWithText("Offline maps").assertIsDisplayed()
        goBack()
        tab("Map").assertIsSelected()
        goBack()
        compose.waitForIdle()
        assertTrue(compose.activity.isFinishing)
    }

    @Test
    fun `an outing opens from what an animal has done, and going back leads to the animal`() {
        show()
        compose.onNodeWithText("Luna").performClick()
        compose.onNodeWithText("Its record").performClick()
        compose.onNodeWithText("Summary ordesa").performClick()
        compose.onNodeWithText("Sheet of luna").assertIsDisplayed()
        tab("Map").assertIsSelected()
    }

    @Test
    fun `the sheet of an animal opens over the map, which comes back when an alert needs it`() {
        show()
        compose.onNodeWithText("Luna").performClick()
        tab("Map").assertIsSelected()
        compose.onNodeWithText("Sheet of luna").performClick()
        compose.onNodeWithText("Luna").performClick()
        request = MapRequest(SubjectId("kira"))
        compose.onNodeWithText("Show kira").assertIsDisplayed()
    }

    @Test
    fun `the way to an animal opens from the map and from its sheet`() {
        show()
        compose.onNodeWithText("Go to Kira").performClick()
        compose.onNodeWithText("Way to kira").performClick()
        compose.onNodeWithText("Luna").performClick()
        compose.onNodeWithText("Go").performClick()
        compose.onNodeWithText("Way to luna").performClick()
        compose.onNodeWithText("Sheet of luna").assertIsDisplayed()
    }

    @Test
    fun `a notification leads to the map from any screen, and only once`() {
        show()
        tab("Animals").performClick()
        compose.onNodeWithText("Nala").performClick()
        request = MapRequest(SubjectId("kira"))
        tab("Map").assertIsSelected()
        compose.onNodeWithText("Show kira").performClick()
        compose.onNodeWithText("Show kira").assertDoesNotExist()
        tab("Animals").performClick()
        compose.onNodeWithText("Editing nala").assertIsDisplayed()
    }

    @Test
    fun `the alerts open their rules and their log, and lead to the map`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Alerts").performClick()
        compose.onNodeWithText("Add a rule").performClick()
        compose.onNodeWithText("Rule without name").performClick()
        compose.onNodeWithText("Leash").performClick()
        compose.onNodeWithText("Rule leash").performClick()
        compose.onNodeWithText("Log").performClick()
        compose.onNodeWithText("Leave the log").performClick()
        compose.onNodeWithText("Where is Nala").performClick()
        tab("Map").assertIsSelected()
        compose.onNodeWithText("Show nala").assertIsDisplayed()
    }

    @Test
    fun `a rule waits while the user draws its zone`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Alerts").performClick()
        compose.onNodeWithText("Add a rule").performClick()
        compose.onNodeWithText("Draw a zone").performClick()
        compose.onNodeWithText("Zone to draw").performClick()
        compose.onNodeWithText("Rule without name").assertIsDisplayed()
    }

    @Test
    fun `the zones and the markers open from the map and from the menu`() {
        show()
        compose.onNodeWithText("My places").performClick()
        tab("More").assertIsSelected()
        val places =
            mapOf(
                "Add a zone" to "Zone to draw",
                "Farm" to "Zone farm",
                "Add a marker" to "Marker to put",
                "Car" to "Marker car",
            )
        for ((place, form) in places) {
            compose.onNodeWithText(place).performClick()
            compose.onNodeWithText(form).performClick()
        }
        goBack()
        compose.onNodeWithText("Zones and markers").performClick()
        compose.onNodeWithText("Farm").assertIsDisplayed()
    }

    @Test
    fun `the setup of a node leads to its templates and to the nodes`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Set up a node").performScrollTo().performClick()
        compose.onNodeWithText("Edit it").performClick()
        compose.onNodeWithText("Template REPEATER").performClick()
        compose.onNodeWithText("Another node").performClick()
        compose.onNodeWithText("Leave the gateways").assertIsDisplayed()
    }

    @Test
    fun `the group goes to another phone, or comes from it`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Private channel").performScrollTo().performClick()
        compose.onNodeWithText("Share it").performClick()
        compose.onNodeWithText("Create it first").performClick()
        compose.onNodeWithText("Join another one").performClick()
        compose.onNodeWithText("Set up my node").performClick()
        compose.onNodeWithText("Edit it").assertIsDisplayed()
        repeat(3) { goBack() }
        compose.onNodeWithText("Gateways").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `everything that goes to a file or comes from it is together`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Share and backups").performScrollTo().performClick()
        val places =
            mapOf("Where it has been" to "Export an animal", "Back up" to "Save it", "Restore" to "Restore it")
        for ((link, place) in places) {
            compose.onNodeWithText(link).performClick()
            compose.onNodeWithText(place).performClick()
        }
        compose.onNodeWithText("Give my group").performClick()
        compose.onNodeWithText("Create it first").performClick()
        compose.onNodeWithText("Join another one").assertIsDisplayed()
        repeat(2) { goBack() }
        compose.onNodeWithText("Take a group").performClick()
        compose.onNodeWithText("Set up my node").assertIsDisplayed()
    }

    @Test
    fun `the setup of a collar leads to what it needs, and to the animal that wears it`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Set up a collar").performScrollTo().performClick()
        compose.onNodeWithText("Set up my node").performClick()
        compose.onNodeWithText("Edit it").assertIsDisplayed()
        goBack()
        compose.onNodeWithText("Another animal").performClick()
        compose.onNodeWithText("Editing a new one").assertIsDisplayed()
        compose.onNodeWithText("With the collar 7").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("One of mine").performClick()
        compose.onNodeWithText("Node 7").performClick()
        compose.onNodeWithText("One of mine").assertIsDisplayed()
    }

    @Test
    fun `an outing starts from its tab, and leads to the map`() {
        show()
        tab("Outings").performClick()
        compose.onNodeWithText("Prepare one").performClick()
        compose.onNodeWithText("Not today").performClick()
        compose.onNodeWithText("Prepare one").performClick()
        compose.onNodeWithText("Go out").performClick()
        tab("Map").assertIsSelected()

        compose.onNodeWithText("Active outing").performClick()
        tab("Outings").assertIsSelected()
        compose.onNodeWithText("Ordesa").performClick()
        compose.onNodeWithText("Its positions").performClick()
        tab("Outings").assertIsSelected()
        compose.onNodeWithText("Export ordesa").performClick()
        compose.onNodeWithText("See it again").performClick()
        compose.onNodeWithText("All its positions").performClick()
        compose.onNodeWithText("Export ordesa").performClick()
        compose.onNodeWithText("Those of an hour").performClick()
        compose.onNodeWithText("Export ordesa from 2026-01-01T10:00:00Z..2026-01-01T11:00:00Z").performClick()
        compose.onNodeWithText("Replay of ordesa").performClick()
        compose.onNodeWithText("Its image").performClick()
        compose.onNodeWithText("Image of ordesa").performClick()
        compose.onNodeWithText("The way of Luna").performClick()
        compose.onNodeWithText("Way of luna in ordesa").performClick()
        compose.onNodeWithText("My way").performClick()
        compose.onNodeWithText("Way of the user in ordesa").performClick()
        compose.onNodeWithText("Change it").performClick()
        compose.onNodeWithText("Edit ordesa").performClick()
        compose.onNodeWithText("Summary ordesa").performClick()
        compose.onNodeWithText("To the map").performClick()
        tab("Map").assertIsSelected()
    }

    @Test
    fun `an outing can also start from the map`() {
        show()
        compose.onNodeWithText("Leave now").performClick()
        tab("Outings").assertIsSelected()
        compose.onNodeWithText("Go out").performClick()
        tab("Map").assertIsSelected()
        tab("Outings").performClick()
        compose.onNodeWithText("Prepare one").assertIsDisplayed()
    }

    @Test
    fun `what is missing before an outing has its place, and the outing waits`() {
        show()
        tab("Outings").performClick()
        compose.onNodeWithText("Prepare one").performClick()
        val places = mapOf("No node" to "Leave the gateways", "No maps" to "Leave the maps", "No animals" to "Close")
        for ((problem, solution) in places) {
            compose.onNodeWithText(problem).performClick()
            compose.onNodeWithText(solution).performClick()
            tab("Outings").performClick()
            compose.onNodeWithText("Go out").assertIsDisplayed()
        }
    }

    @Test
    fun `an animal opens with its form, and from there the species`() {
        show()
        tab("Animals").performClick()
        compose.onNodeWithText("Nala").performClick()
        compose.onNodeWithText("Editing nala").assertIsDisplayed()
        compose.onNodeWithText("Species").performClick()
        compose.onNodeWithText("Leave the species").performClick()
        compose.onNodeWithText("Editing nala").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("Editing a new one").assertIsDisplayed()
        tab("Animals").assertIsSelected()
    }

    @Test
    fun `the nodes open from the animals`() {
        show()
        tab("Animals").performClick()
        compose.onNodeWithText("Nodes").performClick()
        compose.onNodeWithText("A node").performClick()
        compose.onNodeWithText("Who can change it").performClick()
        compose.onNodeWithText("Access of 7").performClick()
        compose.onNodeWithText("Node 7").assertIsDisplayed().performClick()
        compose.onNodeWithText("A node").assertIsDisplayed()
    }

    @Test
    fun `the groups and the archive open from the animals`() {
        show()
        tab("Animals").performClick()
        compose.onNodeWithText("Groups").performClick()
        compose.onNodeWithText("Leave the groups").performClick()
        compose.onNodeWithText("Archive").performClick()
        compose.onNodeWithText("Kira").performClick()
        compose.onNodeWithText("Editing kira").assertIsDisplayed()
    }

    @Test
    fun `the map without animals leads to adding one`() {
        show()
        compose.onNodeWithText("Add from the map").performClick()
        tab("Animals").assertIsSelected()
        compose.onNodeWithText("Editing a new one").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Nala").assertIsDisplayed()
        goBack()
        tab("Map").assertIsSelected()
    }

    @Test
    fun `the settings lead to their sections and to the protocol`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        for ((link, place) in mapOf(
            "Settings of the alerts" to "Leave ALERTS",
            "How it talks to the nodes" to "Leave the protocol",
        )) {
            compose.onNodeWithText(link).performClick()
            compose.onNodeWithText(place).performClick()
        }
        compose.onNodeWithText("Leave the settings").performClick()
        compose.onNodeWithText("Settings").assertExists()
    }

    @Test
    fun `the diagnostics lead to the packets and to the report`() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Diagnostics").performScrollTo().performClick()
        for ((link, place) in mapOf(
            "What the radio hears" to "Leave the packets",
            "Ask for help" to "Leave the report",
        )) {
            compose.onNodeWithText(link).performClick()
            compose.onNodeWithText(place).performClick()
        }
        compose.onNodeWithText("Leave the diagnostics").performClick()
        compose.onNodeWithText("Diagnostics").assertExists()
    }

    @Test
    fun `after a failure the app leads to its report`() {
        hasFailed = true
        show()
        compose.onNodeWithText("What happened").performClick()
        tab("More").assertIsSelected()
        compose.onNodeWithText("Leave the report").performClick()
        compose.onNodeWithText("Diagnostics").performScrollTo().assertExists()
    }
}
