package org.pawtrace.feature.provisioning

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.command.CommandRecord
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NodeContact
import org.pawtrace.core.domain.mesh.NodeName
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.provisioning.CollarAccessControl
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import org.pawtrace.feature.provisioning.access.CollarAccessRoute
import org.pawtrace.feature.provisioning.access.CollarAccessViewModel
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import org.pawtrace.core.designsystem.R as DesignR

/** Which gateways a collar obeys, and who decides it (RF-EXP-05). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class CollarAccessTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FakeClock()
    private val profile = DefaultProtocolProfile.value
    private val settings = InMemorySettingsRepository()
    private val nodes = InMemoryNodeRepository()
    private val commands = InMemoryCommandRepository()
    private val mesh = FakeMeshGateway()
    private val pins = nodePins()
    private val collar = Node(NodeNum(1), longName = "Nala")
    private val own = NodeContact(NodeNum(9), NodeName("My node", "Mine"), PublicKey("b3du"))
    private val marta = Node(NodeNum(11), longName = "Marta", publicKey = PublicKey("bWFydGE="))
    private val luis = Node(NodeNum(12), longName = "Luis", publicKey = PublicKey("bHVpcw=="))

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    /** @param obeyed what the collar has said. */
    private fun open(
        obeyed: Set<PublicKey>? = null,
        owner: NodeContact? = null,
        isConnected: Boolean = true,
        bluetooth: BluetoothState? = null,
    ) {
        runBlocking {
            listOf(collar, marta, luis).forEach { nodes.update(it) }
            bluetooth?.let { nodes.saveBluetooth(collar.num, it) }
            obeyed?.let { nodes.saveAdministrators(collar.num, it) }
            owner?.let { nodes.saveCollar(Samples.owned(collar.num, clock.now()).copy(owner = it)) }
        }
        if (isConnected) {
            val info = GatewayInfo(own.node, "2.7.15", contact = own)
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), info)
        }
        val logger = MaskingLogger(SecretMasker()) {}
        val scheduler =
            CommandScheduler(mesh, commands, InMemoryIntervalRepository(), settings, clock, logger, profile, pins)
        val control = CollarAccessControl(nodes, commands, scheduler, mesh, profile)
        val viewModel = CollarAccessViewModel(collar.num.value, control, pins, settings, clock)
        compose.setContent { PawTraceTheme { CollarAccessRoute(collar.num, {}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    private fun hides(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    private fun clickInDialog(text: String) =
        compose.onNode(hasText(text) and hasAnyAncestor(isDialog())).performClick()

    private fun asked(): List<Pair<CommandType, PublicKey?>> =
        runBlocking { commands.latest(collar.num).first() }.map { it.type to it.key }

    private fun ends(
        status: CommandStatus,
        error: AppError? = null,
    ) {
        runBlocking {
            val command: CommandRecord = commands.latest(collar.num).first().maxBy { it.queuedAt }
            commands.save(command.moveTo(CommandStatus.SENT, clock.now()).moveTo(status, clock.now(), error?.code))
        }
        compose.waitForIdle()
    }

    @Test
    fun `it asks the collar when nobody has done it before`() {
        open()
        shows("Nala")
        shows(text(R.string.access_owner_unknown))
        assertEquals(listOf<Pair<CommandType, PublicKey?>>(CommandType.READ_ADMINISTRATORS to null), asked())
        compose.onNodeWithText(text(R.string.access_ask)).performScrollTo().assertIsNotEnabled()
        hides(text(R.string.access_free))
        hides(text(R.string.access_add))
    }

    @Test
    fun `the user adds the node of a friend, after choosing which one`() {
        open(obeyed = setOf(own.publicKey), owner = own)
        assertTrue(asked().isEmpty(), "It is known, and to ask takes some of what the radio can say")
        shows(text(R.string.access_owner_mine))
        shows(text(R.string.access_add)).performClick()
        compose.onNodeWithText(text(R.string.access_add_text)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.access_add_yes)).assertIsNotEnabled()
        compose.onNodeWithText(marta.num.userId).assertIsDisplayed()
        compose.onNodeWithText("Marta").performClick()
        compose.onNodeWithText(text(R.string.access_add_yes)).assertIsEnabled().performClick()
        compose.waitForIdle()
        hides(text(R.string.access_add_text))
        assertEquals(listOf(CommandType.ADD_ADMINISTRATOR to marta.publicKey), asked())
        compose.onNodeWithText(text(R.string.access_add)).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `the user takes a node off, and never the one of this phone`() {
        open(obeyed = setOf(own.publicKey, marta.publicKey!!, luis.publicKey!!), owner = own)
        shows(text(R.string.access_full))
        hides(text(R.string.access_add))
        compose
            .onNodeWithContentDescription(text(R.string.access_remove_who, "My node"))
            .assertDoesNotExist()
        compose
            .onNodeWithContentDescription(text(R.string.access_remove_who, "Marta"))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(text(R.string.access_remove_text)).assertIsDisplayed()
        clickInDialog(text(R.string.access_cancel))
        assertTrue(asked().isEmpty())
        compose.onNodeWithContentDescription(text(R.string.access_remove_who, "Marta")).performClick()
        clickInDialog(text(R.string.access_remove))
        compose.waitForIdle()
        assertEquals(listOf(CommandType.REMOVE_ADMINISTRATOR to marta.publicKey), asked())
    }

    @Test
    fun `only its owner decides`() {
        val alba = Samples.owned(collar.num, clock.now()).owner
        open(obeyed = setOf(own.publicKey, alba.publicKey, PublicKey("c29tZWJvZHk=")), owner = alba)
        shows(text(R.string.access_owner_other, "Gateway of Alba"))
        shows(text(R.string.access_mine))
        shows(text(R.string.access_owner))
        shows(text(R.string.access_unknown))
        shows(text(R.string.access_key, "c29tZWJv"))
        listOf("My node", "Gateway of Alba", text(R.string.access_unknown)).forEach {
            compose.onNodeWithContentDescription(text(R.string.access_remove_who, it)).assertDoesNotExist()
        }
        hides(text(R.string.access_full))
    }

    @Test
    fun `a collar that does not obey says whom to ask`() {
        val alba = Samples.owned(collar.num, clock.now()).owner
        open(owner = alba)
        ends(CommandStatus.FAILED, AppError.NotAuthorized)
        compose.onNodeWithText(text(AppError.NotAuthorized.message), substring = true).assertIsDisplayed()
        shows(text(R.string.access_ask_owner, "Gateway of Alba"))
        clock.advanceBy(1.minutes)
        compose
            .onNodeWithText(text(R.string.access_ask))
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        compose.waitForIdle()
        hides(text(R.string.access_ask_owner, "Gateway of Alba"))
    }

    @Test
    fun `without owner, whoever sets it up again gets in`() {
        open()
        ends(CommandStatus.FAILED, AppError.NotAuthorized)
        shows(text(R.string.access_set_up_again))
    }

    @Test
    fun `without a node the list is only to look at`() {
        open(obeyed = setOf(own.publicKey), isConnected = false)
        shows(text(R.string.access_not_connected))
        hides(text(R.string.access_add))
    }

    @Test
    fun `an order that could not be stored is not lost in silence`() {
        val problem = AppError.Storage("full")
        commands.failure = AppResult.Err(problem)
        open()
        shows(text(problem.message))
        commands.failure = null
        compose.onNodeWithText(text(R.string.access_ask)).performScrollTo().performClick()
        compose.waitForIdle()
        hides(text(problem.message))
        assertEquals(1, asked().size)
    }

    @Test
    fun `a collar that anyone could open gets a PIN of its own`() {
        open(obeyed = setOf(own.publicKey), owner = own, bluetooth = BluetoothState.FACTORY_PIN)
        shows(text(DesignR.string.bluetooth_factory_pin))
        shows(text(R.string.access_bluetooth_open))
        shows(text(R.string.access_bluetooth_secure)).performClick()
        compose.waitForIdle()
        assertEquals(listOf<Pair<CommandType, PublicKey?>>(CommandType.TURN_ON_BLUETOOTH to null), asked())
    }

    @Test
    fun `the Bluetooth is only turned off after an explanation, and it can come back`() {
        open(obeyed = setOf(own.publicKey), owner = own, bluetooth = BluetoothState.OWN_PIN)
        hides(text(R.string.access_bluetooth_open))
        shows(text(R.string.access_bluetooth_off)).performClick()
        compose.onNodeWithText(text(R.string.access_bluetooth_off_text)).assertIsDisplayed()
        clickInDialog(text(R.string.access_cancel))
        assertTrue(asked().isEmpty())
        shows(text(R.string.access_bluetooth_off)).performClick()
        clickInDialog(text(R.string.access_bluetooth_off_yes))
        compose.waitForIdle()
        assertEquals(listOf<Pair<CommandType, PublicKey?>>(CommandType.TURN_OFF_BLUETOOTH to null), asked())
        runBlocking { nodes.saveBluetooth(collar.num, BluetoothState.OFF) }
        compose.waitForIdle()
        shows(text(R.string.access_bluetooth_on))
        hides(text(R.string.access_bluetooth_off))
    }

    @Test
    fun `whoever does not decide only looks at the Bluetooth`() {
        val alba = Samples.owned(collar.num, clock.now()).owner
        open(obeyed = setOf(own.publicKey, alba.publicKey), owner = alba)
        shows(text(R.string.access_bluetooth_unknown))
        hides(text(R.string.access_bluetooth_off))
        hides(text(R.string.access_bluetooth_on))
        shows(text(R.string.access_bluetooth_ask)).performClick()
        compose.waitForIdle()
        assertEquals(listOf<Pair<CommandType, PublicKey?>>(CommandType.READ_BLUETOOTH to null), asked())
    }

    /** The phone of the tests has no lock. */
    @Test
    fun `the PIN is not for whoever holds a phone without a lock`() {
        runBlocking { pins.save(collar.num, NodePin("482913")) }
        open(obeyed = setOf(own.publicKey), owner = own, bluetooth = BluetoothState.OWN_PIN)
        shows(text(DesignR.string.pin_show)).performClick()
        compose.onNodeWithText(text(DesignR.string.pin_no_lock)).assertIsDisplayed()
        compose.onNodeWithText("482913").assertDoesNotExist()
    }
}
