package org.pawtrace.feature.provisioning

import android.content.Context
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarSetup
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.MeshCheck
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.provisioning.SetupReadiness
import org.pawtrace.core.domain.provisioning.networkOf
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCollarCopyRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.SearchBench
import org.pawtrace.core.testing.fake.nodePins
import org.pawtrace.feature.provisioning.collar.CollarSetupLinks
import org.pawtrace.feature.provisioning.collar.CollarSetupScreen
import org.pawtrace.feature.provisioning.collar.CollarSetupUiEvent
import org.pawtrace.feature.provisioning.collar.CollarSetupViewModel
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/** The whole screen. The test plays the parts of the two nodes and of whoever keeps the connection. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class CollarSetupTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FakeClock(Samples.START)
    private val ownTarget = GatewayTarget.Ble("24:6F:28:AA:BB:CC")
    private val own = GatewayInfo(NodeNum(1), "2.7.0", contact = contact(1, "Mine"))
    private val newTarget = GatewayTarget.Ble("24:6F:28:00:00:07")
    private val new = GatewayInfo(NodeNum(7), "2.7.0", hwModel = "TRACKER_T1000_E", contact = contact(7, NEW_NAME))
    private val fromTheShop =
        NodeConfiguration(role = NodeRole.CLIENT, name = NodeName(NEW_NAME, "0007"), administrators = emptySet())
    private val mesh = FakeMeshGateway()
    private val nodes = InMemoryNodeRepository()
    private val copies = InMemoryCollarCopyRepository()
    private val subjects = InMemorySubjectRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository()
    private val settings = InMemorySettingsRepository()
    private val groups = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    private val choice = ConnectionChoice()
    private val bench = SearchBench(subjects, nodes, positions, mesh, settings, clock)
    private val everyNinetySec = text(R.string.value_every, text(DesignR.string.duration_seconds, 90))
    private val visited = mutableListOf<String>()
    private lateinit var viewModel: CollarSetupViewModel

    private fun contact(
        num: Long,
        name: String,
    ) = NodeContact(NodeNum(num), NodeName(name, name.take(4)), PublicKey("key$num"))

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    private fun open() {
        val profile = DefaultProtocolProfile.value
        val setup = NodeSetup(mesh, JsonHardwareRegistry(), profile, nodePins())
        val check = MeshCheck(nodes, positions, bench.commands, bench.scheduler, settings)
        viewModel =
            CollarSetupViewModel(
                mesh,
                profile,
                NodeDirectory(nodes, subjects, positions, mesh),
                subjects,
                SetupReadiness(mesh, setup, groups, outings, settings),
                CollarSetup(mesh, choice, setup, check, nodes, copies, settings, clock, profile),
                settings,
            )
        val links =
            CollarSetupLinks(
                onBack = { visited += "back" },
                onOpenGateways = { visited += "gateways" },
                onOpenGroup = { visited += "group" },
                onOpenSetup = { visited += "setup" },
                onNewAnimal = { visited += "new animal with ${it.value}" },
                onOpenNode = { visited += "node ${it.value}" },
            )
        compose.setContent {
            PawTraceTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                CollarSetupScreen(state, viewModel::onEvent, {}, links)
            }
        }
        comeBack()
    }

    private fun comeBack() {
        viewModel.onEvent(CollarSetupUiEvent.Shown)
        compose.waitForIdle()
    }

    /** The node of the user, with everything that the collars need. */
    private fun prepareOwnNode() {
        val group = runBlocking { (groups.create("Animals") as AppResult.Ok).value }
        val network = runBlocking { settings.settings.first() }.networkOf(group)
        mesh.localConfig = network.copy(region = "EU_868")
        mesh.connectionState.value = ConnectionState.Ready(ownTarget, own)
    }

    private fun connection(state: ConnectionState) {
        mesh.connectionState.value = state
        settle()
    }

    private fun settle(time: Duration = Duration.ZERO) {
        shadowOf(Looper.getMainLooper()).idleFor(time)
        compose.waitForIdle()
    }

    private fun shows(text: String) {
        compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
    }

    /** Those that are always in sight, wherever the rest is scrolled to. */
    private fun showsFixed(
        @StringRes id: Int,
    ) = compose.onNodeWithText(text(id), substring = true).assertIsDisplayed()

    private fun click(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performClick()
        compose.waitForIdle()
    }

    /** From the search to the changes that the collar needs. */
    private fun visitCollar() {
        mesh.searchResults.value = AppResult.Ok(listOf(NearbyGateway(newTarget, NEW_NAME, rssi = -50)))
        click(DesignR.string.nearby_search)
        compose.onNodeWithText(NEW_NAME).performClick()
        compose.waitForIdle()
        assertEquals(newTarget, choice.visit.value)
        connection(ConnectionState.Bonding(newTarget))
        shows(text(DesignR.string.node_pin_help))
        mesh.localConfig = fromTheShop
        connection(ConnectionState.SettingUp(newTarget, new))
    }

    private fun writeChanges() {
        val changes = context.resources.getQuantityString(R.plurals.setup_write, CHANGES, CHANGES)
        compose.onNodeWithText(changes).performScrollTo().performClick()
        settle()
    }

    /** The collar restarts, and then the node of the user is connected again. */
    private fun returnToOwnNode() {
        shows(text(R.string.collar_restarting))
        connection(ConnectionState.Reconnecting(newTarget, attempt = 1))
        connection(ConnectionState.SettingUp(newTarget, new))
        assertNull(choice.visit.value)
        shows(text(R.string.collar_returning))
        connection(ConnectionState.Ready(ownTarget, own))
        shows(text(R.string.collar_checking))
    }

    private fun answer(type: CommandType) =
        runBlocking {
            val order =
                bench.commands
                    .latest(new.nodeNum)
                    .first()
                    .first { it.type == type && !it.isFinished }
            val sent = order.moveTo(CommandStatus.SENT, clock.now())
            bench.commands.save(sent.moveTo(CommandStatus.ANSWERED, clock.now()))
            settle()
        }

    @Test
    fun `what is missing leads to where it is done`() {
        open()
        showsFixed(R.string.collar_no_node)
        click(R.string.setup_open_gateways)
        mesh.connectionState.value = ConnectionState.Ready(ownTarget, own)
        comeBack()
        showsFixed(R.string.collar_no_group)
        click(R.string.setup_create_group)
        prepareOwnNode()
        mesh.localConfig = NodeConfiguration(region = "EU_868")
        comeBack()
        shows(text(R.string.collar_gateway_first))
        shows(text(DesignR.string.field_main_channel))
        click(R.string.collar_open_setup)
        prepareOwnNode()
        comeBack()
        shows(text(R.string.collar_ready))
        assertEquals(listOf("gateways", "group", "setup"), visited)
    }

    @Test
    fun `during an outing the node of the user stays with the animals`() {
        prepareOwnNode()
        runBlocking { outings.start(Outing(OutingId("1"), "Ordesa", Samples.START)) }
        open()
        showsFixed(R.string.collar_outing)
        compose.onAllNodesWithText(text(DesignR.string.nearby_search)).assertCountEquals(0)
    }

    @Test
    fun `from a new collar to the animal that wears it`() {
        prepareOwnNode()
        open()
        visitCollar()
        shows("SenseCAP T1000-E")
        val name = compose.onNode(hasSetTextAction())
        name.performTextReplacement("Collar ".repeat(9))
        shows(text(R.string.collar_name_too_long))
        name.performTextReplacement("Luna")
        shows(text(R.string.setup_after, "Luna"))
        writeChanges()
        assertEquals("Luna", mesh.localConfig.name?.long)
        assertEquals(setOf(contact(1, "Mine").publicKey), mesh.localConfig.administrators)
        returnToOwnNode()

        answer(CommandType.READ_INTERVALS)
        runBlocking { positions.ingest(Samples.fix(minute = 1, node = new.nodeNum)) }
        settle()
        shows(text(R.string.collar_works))
        click(R.string.collar_new_animal)
        assertEquals("new animal with 7", visited.last())

        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(Samples.subject("Luna"))
            nodes.assign(Samples.subject("Luna").id, new.nodeNum, clock.now())
        }
        settle()
        click(R.string.setup_finish)
        assertEquals("back", visited.last())
    }

    /** RF-PRV-06. */
    @Test
    fun `a collar that somebody reset is offered as it was, and can still be a new one`() {
        runBlocking {
            copies.save(Samples.collarCopy(new.nodeNum, "Luna"))
            copies.save(Samples.collarCopy(NodeNum(8), "Nala"))
        }
        prepareOwnNode()
        open()
        shows(text(R.string.collar_ready_reset))
        visitCollar()
        shows(text(R.string.collar_copy_lost))
        copyOf("Luna").assertIsSelected()
        // What is different is that of the copy.
        shows(text(R.string.setup_after, "Luna"))
        shows(text(R.string.setup_after, everyNinetySec))

        compose.onNodeWithText(text(R.string.collar_copy_none)).performScrollTo().performClick()
        compose.waitForIdle()
        copyOf("Luna").assertIsNotSelected()
        compose.onAllNodesWithText(text(R.string.setup_after, everyNinetySec)).assertCountEquals(0)
        compose.onNode(hasSetTextAction()).assertTextContains(NEW_NAME)

        copyOf("Nala").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextContains("Nala")
        viewModel.onEvent(CollarSetupUiEvent.WriteClicked)
        settle()
        assertEquals("Nala" to 90, mesh.localConfig.name?.long to mesh.localConfig.positionBroadcastSec)
        returnToOwnNode()
    }

    @Test
    fun `without copies there is nothing to choose`() {
        prepareOwnNode()
        open()
        visitCollar()
        compose.onAllNodesWithText(text(R.string.collar_copies)).assertCountEquals(0)
    }

    private fun copyOf(name: String) = compose.onNodeWithText(text(R.string.collar_copy_as, name))

    @Test
    fun `it says what to look at when the collar does not appear`() {
        prepareOwnNode()
        open()
        visitCollar()
        writeChanges()
        returnToOwnNode()
        settle(Duration.ofMinutes(3))
        shows(text(R.string.collar_not_heard))
        compose.onAllNodesWithText(text(R.string.collar_new_animal)).assertCountEquals(0)
        click(R.string.collar_look_again)
        shows(text(R.string.collar_checking))
    }

    @Test
    fun `a collar that does not let the app in leaves everything as it was`() {
        prepareOwnNode()
        open()
        mesh.searchResults.value = AppResult.Ok(listOf(NearbyGateway(newTarget, null, rssi = -90)))
        click(DesignR.string.nearby_search)
        click(DesignR.string.node_nameless)
        connection(ConnectionState.Failed(ConnectionFailure.WRONG_PIN))
        shows(text(DesignR.string.error_con_005))
        assertNull(choice.visit.value)
        shows(text(DesignR.string.node_nameless))
    }

    @Test
    fun `going back from the changes writes nothing`() {
        prepareOwnNode()
        open()
        visitCollar()
        compose.onNodeWithContentDescription(text(DesignR.string.go_back)).performClick()
        compose.waitForIdle()
        shows(text(R.string.collar_ready))
        assertNull(choice.visit.value)
        assertTrue(mesh.configChanges.isEmpty())
        assertEquals(emptyList(), visited)
    }

    @Test
    fun `a write that fails can be tried again, and nobody leaves by mistake in the middle`() {
        prepareOwnNode()
        open()
        visitCollar()
        mesh.configFailure = AppError.Timeout("node")
        writeChanges()
        showsFixed(R.string.setup_failed)
        mesh.configFailure = null
        click(R.string.setup_write_again)
        settle()
        shows(text(R.string.collar_restarting))
        val back = compose.onNodeWithContentDescription(text(DesignR.string.go_back))
        back.performClick()
        click(R.string.collar_leave_no)
        assertEquals(emptyList(), visited)
        back.performClick()
        click(R.string.collar_leave_yes)
        assertEquals(listOf("back"), visited)
    }

    private companion object {
        const val NEW_NAME = "Meshtastic 0007"

        /** What the template of the collars changes in a node from the shop. */
        const val CHANGES = 14
    }
}
