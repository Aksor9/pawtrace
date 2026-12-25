package org.pawtrace.feature.diagnostics

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.designsystem.format.message
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.tracking.ConnectionChoice
import org.pawtrace.core.domain.tracking.ConnectionChoice.Choice
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryGatewayRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.test.assertEquals

/** The whole screen, with a radio that does what the test says. */
@RunWith(AndroidJUnit4::class)
class DiagnosticsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val mesh = FakeMeshGateway()
    private val repository = InMemoryGatewayRepository()
    private val choice = ConnectionChoice()
    private val capture = FakeCapture()
    private val dispatchers =
        object : DispatcherProvider {
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
        }
    private val nodes = InMemoryNodeRepository()
    private val viewModel = DiagnosticsViewModel(mesh, repository, choice, capture, nodes, dispatchers)
    private val pocket = Gateway(GatewayId("pocket"), "Pocket", GatewayTarget.Ble("24:6F:28:AA:BB:CC"))

    /** What the user gets when choosing a file. */
    private var file: OutputStream? = ByteArrayOutputStream()

    private fun text(
        @StringRes id: Int,
    ) = context.getString(id)

    private val opened = mutableListOf<String>()
    private val links =
        DiagnosticsLinks(
            onBack = { opened += "back" },
            onOpenReport = { opened += "report" },
            onOpenPackets = { opened += "packets" },
            onOpenRange = { opened += "range" },
        )

    private fun open(vararg saved: Gateway) {
        runBlocking { saved.forEach { repository.save(it) } }
        compose.setContent {
            PawTraceTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val save = { viewModel.onEvent(DiagnosticsUiEvent.FileChosen { file }) }
                DiagnosticsScreen(state, viewModel::onEvent, save, links)
            }
        }
        compose.waitForIdle()
    }

    private fun shows(text: String) {
        compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    private fun click(
        @StringRes id: Int,
    ) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun count(
        plural: Int,
        messages: Int,
    ) = context.resources.getQuantityString(plural, messages, messages)

    @Test
    fun `from the start to the file`() {
        open(pocket.copy(isDefault = true))
        click(R.string.start)
        shows(text(R.string.waiting))
        assertEquals(Choice.Chosen(pocket.id, attempt = 1), choice.current.value, "It has to connect again")

        capture.receive(messages = 3)
        compose.waitForIdle()
        shows(count(R.plurals.running, 3))
        click(R.string.stop)
        shows(count(R.plurals.finished, 3))

        click(R.string.save)
        shows(text(R.string.saved))
        assertEquals(CONTENT, file.toString())
    }

    @Test
    fun `it says when the file can not be written, and keeps the capture`() {
        capture.receive(messages = 1)
        runBlocking { capture.stop() }
        file = null
        open(pocket.copy(isDefault = true))
        click(R.string.save)
        shows(text(AppError.Storage("").message))
        file = ByteArrayOutputStream()
        click(R.string.save)
        shows(text(R.string.saved))
        click(R.string.start_again)
        shows(text(R.string.waiting))
        compose.onAllNodesWithText(text(R.string.saved)).assertCountEquals(0)
    }

    @Test
    fun `without a node there is nothing to capture`() {
        open()
        shows(text(R.string.no_gateway))
        viewModel.onEvent(DiagnosticsUiEvent.StartClicked)
        assertEquals(CapturePhase.STOPPED, capture.state.value.phase)
    }

    /** RF-NOD-03. */
    @Test
    fun `a hidden node can be shown again`() {
        val num = NodeNum(1)
        runBlocking {
            nodes.update(Node(num, longName = "A neighbour"))
            nodes.update(Node(NodeNum(2), longName = "Collar"))
            nodes.setHidden(num, hidden = true)
        }
        open()
        shows("A neighbour")
        compose.onAllNodesWithText("Collar").assertCountEquals(0)
        compose
            .onNodeWithContentDescription(context.getString(R.string.show_node_description, "A neighbour"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("A neighbour").assertCountEquals(0)
        assertEquals(emptyList(), runBlocking { nodes.nodes.first() }.filter { it.hidden })
    }

    @Test
    fun `the demo has no radio`() {
        mesh.connectionState.value =
            ConnectionState.Ready(GatewayTarget.Simulated("demo"), GatewayInfo(NodeNum(1), "2.7.0"))
        open()
        shows(text(R.string.diagnostics_demo))
        compose.onAllNodesWithText(text(R.string.packets_open)).assertCountEquals(0)
        click(R.string.report_title)
        assertEquals(listOf("report"), opened)
    }

    @Test
    fun `it leads to the packets, to the report and to the range test`() {
        open()
        listOf(R.string.packets_open, R.string.report_title, R.string.range_test_open).forEach(::click)
        assertEquals(listOf("packets", "report", "range"), opened)
    }

    private class FakeCapture : TrafficCapture {
        override val state = MutableStateFlow(CaptureState())

        override suspend fun start() {
            state.value = CaptureState(CapturePhase.WAITING)
        }

        override suspend fun stop() = state.update { it.copy(phase = CapturePhase.STOPPED) }

        override suspend fun read() = CONTENT

        fun receive(messages: Int) {
            state.value = CaptureState(CapturePhase.RUNNING, messages)
        }
    }

    private companion object {
        const val CONTENT = "# started 2026-07-04T09:00:00Z\n0 GgUIgZisUA==\n"
    }
}
