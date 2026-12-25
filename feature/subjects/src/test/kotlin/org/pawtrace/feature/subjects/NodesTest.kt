package org.pawtrace.feature.subjects

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.hardware.HardwareCapabilities
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.repository.NodeRepository
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryHardwareRegistry
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.feature.subjects.nodes.NodeRoute
import org.pawtrace.feature.subjects.nodes.NodeViewModel
import org.pawtrace.feature.subjects.nodes.NodesRoute
import org.pawtrace.feature.subjects.nodes.NodesViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The list of nodes, and what can be done with each one. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class NodesTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FakeClock()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val settings = InMemorySettingsRepository()
    private val mesh = FakeMeshGateway()
    private val directory = NodeDirectory(nodes, subjects, InMemoryPositionRepository(nodes), mesh)
    private val collar = Node(NodeNum(1), longName = "Collar 1", lastHeardAt = clock.now() - 2.minutes, lastSnr = -7f)
    private val spare = Node(NodeNum(2), longName = "Collar 2", lastHeardAt = clock.now() - 5.hours, lastSnr = 4.5f)
    private val tracker =
        HardwareCapabilities.CONSERVATIVE.copy(hwModel = "TRACKER_T1000_E", productName = "SenseCAP", hasBuzzer = true)
    private val opened = mutableListOf<NodeNum>()
    private var isClosed = false
    private var hasOpenedAccess = false

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    private fun fill(vararg known: Node) =
        runBlocking {
            subjects.saveSpecies(Animals.dog)
            listOf(Animals.nala, Animals.bimba).forEach { subjects.save(it) }
            known.forEach { nodes.update(it) }
        }

    private fun openList() {
        val viewModel = NodesViewModel(directory, settings, clock)
        compose.setContent {
            PawTraceTheme { NodesRoute(opened::add, onBack = { isClosed = true }, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun open(
        num: NodeNum,
        nodes: NodeRepository = this.nodes,
    ) {
        val viewModel = NodeViewModel(num.value, directory, nodes, InMemoryHardwareRegistry(tracker), settings, clock)
        compose.setContent {
            PawTraceTheme { NodeRoute(num, { isClosed = true }, { hasOpenedAccess = true }, viewModel = viewModel) }
        }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun clickInDialog(text: String) {
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    private fun wearer(num: NodeNum) = runBlocking { nodes.subjectOf(num) }

    @Test
    fun `without nodes it says how to hear them`() {
        openList()
        compose.onNodeWithText(text(R.string.nodes_none)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.nodes_order)).assertDoesNotExist()
    }

    /** RF-NOD-02. */
    @Test
    fun `the list can be filtered and ordered`() {
        fill(collar, spare)
        runBlocking { nodes.assign(Animals.nala.id, collar.num, clock.now()) }
        openList()
        compose.onNodeWithText(text(R.string.node_worn, "Nala"), substring = true).assertIsDisplayed()
        assertTrue(top("Collar 1") < top("Collar 2"), "The last heard is the first")
        click(text(R.string.nodes_order))
        click(text(R.string.order_signal))
        assertTrue(top("Collar 2") < top("Collar 1"), "It has the best signal")

        click(text(R.string.filter_unassigned))
        compose.onNodeWithText("Collar 1").assertDoesNotExist()
        val recent = text(R.string.filter_recent, Defaults.UI_NODES_HEARD_WITHIN_MIN.default)
        compose.onNodeWithText(recent).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.nodes_no_match)).assertIsDisplayed()
        click(text(R.string.nodes_clear))
        click("Collar 1")
        assertEquals(listOf(collar.num), opened)
    }

    @Test
    fun `the node of the user is not taken for a collar`() {
        fill(collar)
        mesh.connectionState.value =
            ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(collar.num, "2.7.0"))
        openList()
        compose.onNodeWithText(text(R.string.node_gateway), substring = true).assertIsDisplayed()
    }

    /** RF-ANI-02. */
    @Test
    fun `a node goes from one animal to another only after accepting`() {
        fill(collar, spare)
        runBlocking { nodes.assign(Animals.bimba.id, spare.num, clock.now()) }
        open(collar.num)
        click(text(R.string.node_assign))
        compose.onNodeWithText(text(R.string.accept)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.node_replaces, "Collar 2"), useUnmergedTree = true).assertIsDisplayed()
        clickInDialog("Nala")
        assertEquals(null, wearer(collar.num))
        clickInDialog(text(R.string.accept))
        assertEquals(Animals.nala.id, wearer(collar.num))
        compose.onNodeWithText(text(R.string.node_worn, "Nala")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.node_hide)).assertDoesNotExist()
        click(text(R.string.node_access))
        assertTrue(hasOpenedAccess)

        clock.advanceBy(1.hours)
        click(text(R.string.node_take_off))
        compose.onNodeWithText(text(R.string.node_access)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.node_unworn)).assertIsDisplayed()
        val history = runBlocking { nodes.assignments.first() }.single { it.nodeNum == collar.num }
        assertEquals(clock.now(), history.unassignedAt)
        assertFalse(isClosed)
    }

    @Test
    fun `what could not be stored can be tried again`() {
        fill(collar)
        runBlocking { nodes.assign(Animals.nala.id, collar.num, clock.now()) }
        val problem = AppError.Storage("full")
        var isFull = true
        val fragile =
            object : NodeRepository by nodes {
                override suspend fun unassign(
                    num: NodeNum,
                    at: Instant,
                ) = if (isFull) AppResult.Err(problem) else this@NodesTest.nodes.unassign(num, at)
            }
        open(collar.num, fragile)
        click(text(R.string.node_take_off))
        compose.onNodeWithText(text(problem.message)).assertIsDisplayed()
        assertEquals(Animals.nala.id, wearer(collar.num))
        isFull = false
        click(text(problem.suggestedAction.label))
        compose.onNodeWithText(text(problem.message)).assertDoesNotExist()
        assertEquals(null, wearer(collar.num))
    }

    /** SDD §15.2. */
    @Test
    fun `a collar with another key waits until the user says that it is the same one`() {
        fill(collar.copy(publicKey = PublicKey("b2xk")))
        runBlocking {
            nodes.assign(Animals.nala.id, collar.num, clock.now())
            nodes.update(collar.copy(publicKey = PublicKey("bmV3")))
        }
        open(collar.num)
        compose.onNodeWithText(text(R.string.key_changed, "Collar 1", "Nala")).assertIsDisplayed()
        assertEquals(null, wearer(collar.num))
        click(text(R.string.key_trust))
        compose.onNodeWithText(text(R.string.key_trust)).assertDoesNotExist()
        assertEquals(Animals.nala.id, wearer(collar.num))
    }

    /** RF-NOD-03. */
    @Test
    fun `a node of someone else can be hidden`() {
        fill(collar)
        open(collar.num)
        click(text(R.string.node_hide))
        clickInDialog(text(R.string.subjects_cancel))
        assertFalse(isClosed)
        click(text(R.string.node_hide))
        clickInDialog(text(R.string.node_hide))
        assertTrue(isClosed)
        assertTrue(runBlocking { nodes.nodes.first() }.single().hidden)
    }

    @Test
    fun `without animals a node can not be put on anyone`() {
        runBlocking { nodes.update(collar) }
        open(collar.num)
        compose.onNodeWithText(text(R.string.node_no_animals)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.node_assign)).assertDoesNotExist()
    }

    @Test
    fun `a node that the app has forgotten closes its screen`() {
        open(collar.num)
        assertTrue(isClosed)
    }

    /** RF-NOD-04. */
    @Test
    fun `the sheet says what the node can do, and what is unknown`() {
        fill(collar.copy(hwModel = tracker.hwModel, role = "TRACKER", hopsAway = 2, lastRssi = -90), spare)
        open(collar.num)
        val facts =
            listOf(
                collar.num.userId,
                "SenseCAP",
                text(R.string.sheet_firmware_unknown),
                "TRACKER",
                text(R.string.node_signal, -7f) + " · " + text(R.string.sheet_rssi, -90),
                context.resources.getQuantityString(R.plurals.sheet_path_hops, 2, 2),
                text(R.string.sheet_buzzer_yes),
                text(R.string.sheet_unverified),
            )
        facts.forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun `an unknown model promises nothing`() {
        fill(collar.copy(hwModel = "RAK4631", hopsAway = 0))
        open(collar.num)
        listOf("RAK4631", text(R.string.sheet_path_direct), text(R.string.sheet_model_unknown))
            .forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithText(text(R.string.sheet_buzzer)).assertDoesNotExist()
    }
}
