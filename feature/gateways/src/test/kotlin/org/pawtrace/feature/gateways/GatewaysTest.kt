package org.pawtrace.feature.gateways

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
import org.pawtrace.core.common.SuggestedAction
import org.pawtrace.core.designsystem.component.PinDialog
import org.pawtrace.core.designsystem.format.label
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.GatewayProblem
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodePin
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.domain.tracking.ConnectionChoice.Choice
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.nodePins
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.pawtrace.core.designsystem.R as DesignR

/** The whole screen, with a gateway that does what the test says. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class GatewaysTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val mesh = FakeMeshGateway()
    private val repository = InMemoryGatewayRepository()
    private val choice = ConnectionChoice()
    private val pins = nodePins()
    private val viewModel = GatewaysViewModel(mesh, repository, choice, pins, DefaultProtocolProfile.value)

    /** What Android was asked to do for the user. */
    private val solved = mutableListOf<SuggestedAction>()

    /** What the lock of the phone says. */
    private var isOwner = true
    private val pocket = Gateway(GatewayId("pocket"), "Pocket", GatewayTarget.Ble("24:6F:28:AA:BB:CC"))
    private val home = Gateway(GatewayId("home"), "Home", GatewayTarget.Tcp("192.168.1.20", 4403))

    private fun text(
        @StringRes id: Int,
        vararg arguments: Any,
    ) = context.getString(id, *arguments)

    /** @param onDone if it is the first time that the user opens the app. */
    private fun open(
        vararg saved: Gateway,
        onDone: (() -> Unit)? = null,
    ) {
        runBlocking { saved.forEach { repository.save(it) } }
        compose.setContent {
            PawTraceTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                var dialog by remember { mutableStateOf<GatewaysDialog?>(null) }
                val solve = { action: SuggestedAction, retry: GatewaysUiEvent ->
                    solved += action
                    viewModel.onEvent(retry)
                }
                val actions =
                    GatewaysActions(viewModel::onEvent, solve, { dialog = it }) {
                        viewModel.onEvent(GatewaysUiEvent.PinAsked(it, isOwner))
                    }
                if (onDone == null) GatewaysScreen(state, actions, {}) else GatewaySetupScreen(state, actions, onDone)
                state.pin?.let { PinDialog(it.name, it.answer) { viewModel.onEvent(GatewaysUiEvent.PinHidden) } }
                dialog?.let { GatewaysDialog(it, state.usualPort, viewModel::onEvent) { dialog = null } }
            }
        }
        compose.waitForIdle()
    }

    private fun shows(text: String) {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun click(text: String) {
        shows(text)
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun saved(): List<Gateway> = runBlocking { repository.gateways.first() }

    private fun assertExplains(error: AppError) {
        shows(text(error.message))
        val action = text(error.suggestedAction.label)
        if (error.suggestedAction == SuggestedAction.DISMISS) {
            compose.onAllNodesWithText(action).assertCountEquals(0)
        } else {
            shows(action)
        }
    }

    @Test
    fun `each cause that the user has to solve says how`() {
        open(pocket)
        for (cause in ConnectionFailure.entries) {
            mesh.connectionState.value = ConnectionState.Failed(cause)
            compose.waitForIdle()
            assertExplains(cause.error)
            // There is always one way to try again, and only one.
            val isDeadEnd = cause.error.suggestedAction == SuggestedAction.DISMISS
            compose.onAllNodesWithText(text(R.string.connect)).assertCountEquals(if (isDeadEnd) 1 else 0)
        }
    }

    @Test
    fun `each problem of the gateway says how to solve it`() {
        open(pocket)
        for (problem in GatewayProblem.entries) {
            val gateway = GatewayInfo(NodeNum(1), "2.5.0")
            mesh.connectionState.value = ConnectionState.Incompatible(pocket.target, gateway, setOf(problem))
            compose.waitForIdle()
            assertExplains(problem.error)
        }
    }

    @Test
    fun `each reason why the phone can not search says how to solve it, and then it searches`() {
        open()
        val reasons =
            listOf(
                AppError.BluetoothOff,
                AppError.BluetoothNotAllowed,
                AppError.LocationNotAllowed,
                AppError.LocationOff,
                AppError.SearchFailed(2),
            )
        for (reason in reasons) {
            mesh.searchResults.value = AppResult.Err(reason)
            viewModel.onEvent(GatewaysUiEvent.SearchClicked)
            compose.waitForIdle()
            assertExplains(reason)
            // Without that permission, a node over Wi-Fi still works (SDD §15.1).
            shows(text(R.string.add_address))
        }
        mesh.searchResults.value = AppResult.Ok(emptyList())
        click(text(DesignR.string.action_retry))
        assertEquals(listOf(SuggestedAction.RETRY), solved)
        shows(text(DesignR.string.nearby_searching))
    }

    @Test
    fun `after a wrong PIN it can try again`() {
        open(pocket)
        mesh.connectionState.value = ConnectionState.Failed(ConnectionFailure.WRONG_PIN)
        compose.waitForIdle()
        click(text(DesignR.string.action_retry))
        assertEquals(Choice.Chosen(pocket.id, attempt = 1), choice.current.value)
        click(text(DesignR.string.action_retry))
        assertEquals(Choice.Chosen(pocket.id, attempt = 2), choice.current.value)
    }

    @Test
    fun `while Android asks for the PIN it says where the PIN is`() {
        open(pocket)
        mesh.connectionState.value = ConnectionState.Bonding(pocket.target)
        compose.waitForIdle()
        shows(text(DesignR.string.node_pin_help))
    }

    @Test
    fun `it helps after the second failure, according to how the node is reached`() {
        open(pocket, home)
        mesh.connectionState.value = ConnectionState.Reconnecting(pocket.target, attempt = 1)
        compose.waitForIdle()
        compose.onAllNodesWithText(text(DesignR.string.error_con_002)).assertCountEquals(0)
        mesh.connectionState.value = ConnectionState.Reconnecting(pocket.target, attempt = 2)
        compose.waitForIdle()
        shows(text(DesignR.string.error_con_002))
        choice.connect(home.id)
        mesh.connectionState.value = ConnectionState.Reconnecting(home.target, attempt = 2)
        compose.waitForIdle()
        shows(text(R.string.network_help))
    }

    @Test
    fun `a node that was found is saved, and the app connects to it`() {
        open()
        shows(text(R.string.none))
        click(text(DesignR.string.nearby_search))
        shows(text(DesignR.string.nearby_searching))
        val found = NearbyGateway(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), "T-Beam_bbcc", rssi = -60)
        mesh.searchResults.value = AppResult.Ok(listOf(found))
        compose.waitForIdle()
        shows("${text(DesignR.string.nearby_signal_strong, -60)} · 24:6F:28:AA:BB:CC")
        click("T-Beam_bbcc")
        val gateway = saved().single()
        assertEquals("T-Beam_bbcc" to found.target, gateway.displayName to gateway.target)
        assertEquals(gateway.id, assertIs<Choice.Chosen>(choice.current.value).gateway)
        // Another time, it is the same one.
        click(text(DesignR.string.nearby_search_again))
        viewModel.onEvent(GatewaysUiEvent.NearbyClicked(found.copy(name = "Renamed"), ""))
        compose.waitForIdle()
        assertEquals(listOf(gateway), saved())
    }

    @Test
    fun `a search can stop, and says when it found nothing`() {
        open()
        click(text(DesignR.string.nearby_search))
        click(text(DesignR.string.nearby_stop))
        shows(text(DesignR.string.nearby_none))
        shows(text(DesignR.string.nearby_search_again))
    }

    /**
     * In a wider screen, the windows of Robolectric ignore the width that a dialog with a text field asks
     * for, and measure it again for ever.
     */
    @Test
    @Config(qualifiers = "w320dp-h720dp")
    fun `a node of the local network needs a valid port`() {
        open()
        click(text(R.string.add_address))
        val connect = { compose.onNodeWithText(text(R.string.connect)) }
        connect().assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.host)).performTextInput("node.local")
        compose.onNodeWithText("4403").performTextReplacement("99999")
        compose.onNodeWithText(text(R.string.port_error)).assertIsDisplayed()
        connect().assertIsNotEnabled()
        compose.onNodeWithText("99999").performTextReplacement("4404")
        connect().performClick()
        compose.waitForIdle()
        assertEquals(GatewayTarget.Tcp("node.local", 4404), saved().single().target)
        assertIs<Choice.Chosen>(choice.current.value)
    }

    @Test
    fun `the user chooses among the saved ones`() {
        open(pocket, home)
        assertEquals(pocket.id, saved().single { it.isDefault }.id)
        click(text(R.string.connect))
        assertEquals(home.id, assertIs<Choice.Chosen>(choice.current.value).gateway)
        click(text(R.string.make_default))
        assertEquals(home.id, saved().single { it.isDefault }.id)
        click(text(R.string.disconnect))
        assertEquals(Choice.Disconnected, choice.current.value)
    }

    @Test
    fun `it forgets a gateway only after asking`() {
        open(pocket)
        click(text(R.string.forget))
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        compose.waitForIdle()
        assertEquals(1, saved().size)
        click(text(R.string.forget))
        compose.onNodeWithText(text(R.string.forget_title, "Pocket")).assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.forget)).onLast().performClick()
        compose.waitForIdle()
        assertEquals(emptyList(), saved())
        shows(text(R.string.none))
    }

    @Test
    fun `the first time, the user goes on when the node is connected, or before`() {
        var times = 0
        open(pocket, onDone = { times++ })
        compose.onNodeWithText(text(R.string.setup_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.setup_later)).performClick()
        assertEquals(1, times)
        // Something in the node has to change, and until then it brings no positions.
        val gateway = GatewayInfo(NodeNum(1), "2.7.0")
        mesh.connectionState.value =
            ConnectionState.Incompatible(pocket.target, gateway, setOf(GatewayProblem.REGION_NOT_SET))
        compose.waitForIdle()
        assertExplains(AppError.RegionNotSet)
        compose.onAllNodesWithText(text(R.string.setup_done)).assertCountEquals(0)
        mesh.connectionState.value = ConnectionState.Ready(pocket.target, gateway)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.setup_done)).performClick()
        assertEquals(2, times)
    }

    @Test
    fun `a firmware that nobody has tested yet is only a warning`() {
        open(pocket)
        val tested = GatewayInfo(NodeNum(1), "2.7.0")
        val warning = text(R.string.firmware_untested, "2.99.0")
        mesh.connectionState.value = ConnectionState.Ready(pocket.target, tested)
        compose.waitForIdle()
        compose.onAllNodesWithText(warning).assertCountEquals(0)
        val untested = tested.copy(firmware = "2.99.0", isFirmwareUntested = true)
        mesh.connectionState.value = ConnectionState.Ready(pocket.target, untested)
        compose.waitForIdle()
        shows(warning)
    }

    @Test
    fun `in the demo there is nothing to connect`() {
        mesh.connectionState.value =
            ConnectionState.Ready(GatewayTarget.Simulated("demo"), GatewayInfo(NodeNum(1), "2.7.0"))
        open()
        compose.onNodeWithText(text(R.string.gateways_demo)).assertIsDisplayed()
        compose.onAllNodesWithText(text(DesignR.string.nearby_search)).assertCountEquals(0)
    }

    @Test
    fun `the owner of the phone sees the PIN that the app gave to the node`() {
        runBlocking { pins.save(NodeNum(1), NodePin("482913"), pocket.target) }
        open(pocket)
        click(text(DesignR.string.pin_show))
        compose.onNodeWithText("482913").assertIsDisplayed()
        compose.onNodeWithText(text(DesignR.string.pin_close)).performClick()
        compose.onNodeWithText("482913").assertDoesNotExist()
        isOwner = false
        click(text(DesignR.string.pin_show))
        compose.onNodeWithText(text(DesignR.string.pin_no_lock)).assertIsDisplayed()
        compose.onNodeWithText("482913").assertDoesNotExist()
    }

    @Test
    fun `the app does not invent the PIN of a node that it has not set up`() {
        open(pocket)
        click(text(DesignR.string.pin_show))
        compose.onNodeWithText(text(DesignR.string.pin_unknown)).assertIsDisplayed()
    }
}
