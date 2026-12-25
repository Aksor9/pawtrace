package org.pawtrace.feature.provisioning

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.NodeChannel
import org.pawtrace.core.domain.mesh.NodeConfiguration
import org.pawtrace.core.domain.nodes.NodeDirectory
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.GroupChannels
import org.pawtrace.core.domain.provisioning.NodeSetup
import org.pawtrace.core.domain.provisioning.NodeTemplate
import org.pawtrace.core.domain.repository.Secret
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.settings.NodeField
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.NodeRole
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySecretStore
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.nodePins
import org.pawtrace.feature.provisioning.setup.NodeSetupLinks
import org.pawtrace.feature.provisioning.setup.NodeSetupScreen
import org.pawtrace.feature.provisioning.setup.NodeSetupViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.pawtrace.core.designsystem.R as DesignR

/** The whole screen, with a node that does what the test says. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class NodeSetupTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val target = GatewayTarget.Ble("24:6F:28:AA:BB:CC")
    private val info = GatewayInfo(NodeNum(7), "2.7.0", hwModel = "TRACKER_T1000_E")
    private val fromTheShop =
        NodeConfiguration(
            region = "EU_868",
            role = NodeRole.CLIENT,
            positionBroadcastSec = 900,
            gpsUpdateSec = 0,
            smartBroadcast = true,
        )
    private val mesh = FakeMeshGateway(localConfig = fromTheShop)
    private val nodes = InMemoryNodeRepository()
    private val subjects = InMemorySubjectRepository()
    private val settings = InMemorySettingsRepository()
    private var edited: NodeTemplate? = null
    private val channels = GroupChannels(InMemorySecretStore(), SecretMasker(), DefaultProtocolProfile.value)
    private var hasGoneBack = false
    private var hasOpenedGateways = false
    private var hasOpenedGroup = false

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    private fun open(connection: ConnectionState = ConnectionState.Ready(target, info)) {
        mesh.connectionState.value = connection
        val directory = NodeDirectory(nodes, subjects, InMemoryPositionRepository(nodes), mesh)
        val setup = NodeSetup(mesh, JsonHardwareRegistry(), DefaultProtocolProfile.value, nodePins())
        val viewModel = NodeSetupViewModel(mesh, directory, settings, channels, setup, DefaultProtocolProfile.value)
        val links =
            NodeSetupLinks(
                { hasGoneBack = true },
                { hasOpenedGateways = true },
                { hasOpenedGroup = true },
                { edited = it },
            )
        compose.setContent {
            PawTraceTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                NodeSetupScreen(state, viewModel::onEvent, links)
            }
        }
        compose.waitForIdle()
    }

    private fun connection(state: ConnectionState) {
        mesh.connectionState.value = state
        compose.waitForIdle()
    }

    private fun restart(info: GatewayInfo = this.info) {
        connection(ConnectionState.Reconnecting(target, attempt = 1))
        connection(ConnectionState.Ready(target, info))
    }

    private fun shows(text: String) {
        compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun hides(
        @StringRes id: Int,
    ) = compose.onAllNodesWithText(text(id)).assertCountEquals(0)

    /** Those of the bottom are always in sight. */
    private fun clickBelow(text: String) {
        compose.onNodeWithText(text).assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    /** The button is after all of them. */
    private fun write(changes: Int) {
        shows(writeButton(changes))
        clickBelow(writeButton(changes))
    }

    private fun writeButton(changes: Int) = context.resources.getQuantityString(R.plurals.setup_write, changes, changes)

    /** A node from the shop is silent until it knows which rules it has to follow. */
    @Test
    fun `a node without a region needs one before anything else`() {
        mesh.localConfig = fromTheShop.copy(region = null)
        open(ConnectionState.Incompatible(target, info, setOf(GatewayProblem.REGION_NOT_SET)))
        shows(text(R.string.region_missing))
        shows(text(R.string.region_first))
        compose.onNodeWithText(text(R.string.region_choose)).performScrollTo().performClick()
        compose.onAllNodesWithText("Australia, New Zealand").assertCountEquals(2)
        compose.onNodeWithText("EU_868").performScrollTo().performClick()
        shows(text(R.string.setup_before, text(R.string.value_none)))
        shows(text(R.string.setup_after, "EU_868"))
        write(changes = 4)
        assertEquals("EU_868", mesh.localConfig.region)
        restart()
        shows(text(R.string.setup_kept))
        hides(R.string.region_missing)
    }

    @Test
    fun `the user sees each change, writes them and knows that the node kept them`() {
        open()
        compose.onNodeWithText(text(R.string.template_gateway)).assertIsSelected()
        shows("SenseCAP T1000-E")
        shows(text(DesignR.string.field_position))
        shows(text(R.string.setup_before, text(R.string.value_every, "15 min")))
        shows(text(R.string.setup_after, text(R.string.value_every, "90 s")))
        shows(text(R.string.setup_before, text(R.string.value_firmware)))
        shows(text(R.string.setup_before, text(R.string.value_unknown)))

        write(changes = 3)
        compose.onNodeWithText(text(R.string.setup_restarting)).assertIsDisplayed()
        hides(R.string.setup_what)
        restart()
        shows(text(R.string.setup_kept))
        assertEquals(90, mesh.localConfig.positionBroadcastSec)
        assertEquals(true, mesh.localConfig.smartBroadcast, "The template does not say it")
        // Without having to look for it.
        compose.onNodeWithText(text(R.string.setup_kept)).assertIsDisplayed()
        clickBelow(text(R.string.setup_finish))
        assertTrue(hasGoneBack)
    }

    @Test
    fun `it says what the node did not keep, and why`() {
        val open = info.copy(publicChannels = setOf(0))
        open(ConnectionState.Ready(target, open))
        write(changes = 3)
        mesh.localConfig = mesh.localConfig.copy(positionBroadcastSec = 3600)
        restart(open)
        shows(text(R.string.setup_not_kept))
        shows(text(R.string.setup_public_channel))
        shows(text(R.string.setup_has, text(R.string.value_every, "1 h")))
        clickBelow(writeButton(changes = 1))
        compose.onNodeWithText(text(R.string.setup_restarting)).assertIsDisplayed()
    }

    @Test
    fun `a write that fails can be tried again`() {
        open()
        mesh.configFailure = AppError.Timeout("node configuration")
        write(changes = 3)
        val cause = text(AppError.Timeout("").message)
        compose.onNodeWithText(text(R.string.setup_failure, cause, text(R.string.setup_failed))).assertIsDisplayed()
        mesh.configFailure = null
        clickBelow(text(R.string.setup_write_again))
        restart()
        shows(text(R.string.setup_kept))
        // Everything is written each time, because the node can have a part of it.
        assertEquals(
            NodeRole.CLIENT,
            mesh.configChanges
                .single()
                .second.values.role,
        )
    }

    @Test
    fun `a node that does not answer after it restarts can be checked later`() {
        open()
        write(changes = 3)
        mesh.configFailure = AppError.Timeout("node configuration")
        restart()
        mesh.configFailure = null
        clickBelow(text(R.string.setup_check))
        shows(text(R.string.setup_kept))
    }

    /** If not, the user would not know why the map stops. */
    @Test
    fun `the user knows that the new channel leaves behind the collars that do not have it`() {
        putOnLuna(Node(NodeNum(8), longName = "Luna's collar"))
        open()
        hides(R.string.setup_collars_too)
        runBlocking { channels.create("Dogs") }
        compose.waitForIdle()
        shows(text(R.string.setup_collars_too))
        write(changes = 7)
        restart()
        shows(text(R.string.setup_kept))
        hides(R.string.setup_collars_too)
    }

    private fun putOnLuna(node: Node) =
        runBlocking {
            val luna = Samples.subject("luna")
            nodes.update(node)
            subjects.saveSpecies(listOf(Samples.DOG))
            subjects.save(luna)
            nodes.assign(luna.id, node.num, Samples.START)
        }

    @Test
    fun `the node of an animal gets the template of a collar`() {
        putOnLuna(Node(info.nodeNum, longName = "Luna's collar"))
        open()
        shows("Luna's collar")
        compose.onNodeWithText(text(R.string.template_tracker)).assertIsSelected()
        shows(text(DesignR.string.field_bell))
        compose.onNodeWithText(text(R.string.setup_edit_template)).performScrollTo().performClick()
        assertEquals(NodeTemplate.TRACKER, edited)
    }

    @Test
    fun `a model without a buzzer does not get the bell, and the app says it`() {
        open(ConnectionState.Ready(target, info.copy(hwModel = "HELTEC_V3")))
        compose.onNodeWithText(text(R.string.template_tracker)).performScrollTo().performClick()
        compose.waitForIdle()
        shows(text(R.string.limit_unknown_buzzer))
        hides(DesignR.string.field_bell)
    }

    @Test
    fun `a node that is already like the template, and a template that says nothing`() {
        runBlocking { settings.set(Defaults.TPL_GATEWAY_FIELDS, setOf(NodeField.ROLE)) }
        open()
        shows(text(R.string.setup_nothing))
        clickBelow(text(R.string.setup_write_again))
        assertEquals(1, mesh.configChanges.size)
        restart()
        runBlocking { settings.set(Defaults.TPL_GATEWAY_FIELDS, emptySet()) }
        compose.waitForIdle()
        shows(text(R.string.setup_writes_nothing))
        hides(R.string.setup_write_again)
    }

    @Test
    fun `without a node, and with one that does not answer`() {
        open(ConnectionState.Idle)
        clickBelow(text(R.string.setup_open_gateways))
        assertTrue(hasOpenedGateways)
        mesh.configFailure = AppError.Timeout("node configuration")
        connection(ConnectionState.Ready(target, info))
        val error = AppError.Timeout("")
        compose.onNodeWithText(text(error.message)).assertIsDisplayed()
        mesh.configFailure = null
        restart()
        shows(text(R.string.setup_changes))
    }

    @Test
    fun `another node in the middle of a write starts again`() {
        open()
        write(changes = 3)
        mesh.localConfig = fromTheShop
        connection(ConnectionState.Ready(target, info.copy(nodeNum = NodeNum(8), hwModel = null)))
        shows(text(R.string.setup_unknown_model))
        shows(writeButton(changes = 3))
    }

    @Test
    fun `without a private channel, the app offers to create it`() {
        open()
        compose.onNodeWithText(text(R.string.setup_create_group)).performClick()
        assertTrue(hasOpenedGroup)
    }

    /** S10-T03. The key is never on the screen. */
    @Test
    fun `the node gets the private channel of the group`() {
        val public = NodeChannel("LongFast", Secret(byteArrayOf(1)), isPublic = true, positionPrecisionBits = 13)
        mesh.localConfig = fromTheShop.copy(mainChannel = public)
        runBlocking { channels.create("Perras") }
        open()
        compose.onNodeWithText(text(R.string.setup_create_group)).assertDoesNotExist()
        val before = text(R.string.value_channel_rough_place, text(R.string.value_channel_public, "LongFast"))
        shows(text(R.string.setup_before, before))
        shows(text(R.string.setup_after, text(R.string.value_channel_private, "Perras")))
    }

    @Test
    fun `two channels with the same name and another key are not the same`() {
        val other = NodeChannel("Perras", Secret("another"), isPublic = false, positionPrecisionBits = 32)
        mesh.localConfig = fromTheShop.copy(mainChannel = other)
        runBlocking { channels.create("Perras") }
        open()
        val name = text(R.string.value_channel_private, "Perras")
        shows(text(R.string.setup_before, text(R.string.value_channel_other_key, name)))
    }
}
