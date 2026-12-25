package org.pawtrace.feature.diagnostics

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketFilter
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.feature.diagnostics.packets.PacketsScreen
import org.pawtrace.feature.diagnostics.packets.PacketsUiState
import org.pawtrace.feature.diagnostics.report.ReportActions
import org.pawtrace.feature.diagnostics.report.ReportProgress
import org.pawtrace.feature.diagnostics.report.ReportScreen
import org.pawtrace.feature.diagnostics.report.ReportUiState

class DiagnosticsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val ready = DiagnosticsUiState(isLoading = false, hasGateway = true)

    private fun captureScreen(
        name: String,
        state: DiagnosticsUiState,
    ) = capture(name) { DiagnosticsScreen(state, {}, {}, DiagnosticsLinks({}, {}, {}, {}), Modifier.height(1_400.dp)) }

    @Test
    fun loading() = captureScreen("loading", DiagnosticsUiState())

    @Test
    fun empty() = captureScreen("empty", ready.copy(hasGateway = false))

    @Test
    fun start() = captureScreen("start", ready)

    @Test
    fun hiddenNodes() {
        val nodes = listOf(Node(NodeNum(1), longName = "A neighbour"), Node(NodeNum(2)))
        captureScreen("hidden-nodes", ready.copy(hasGateway = false, hiddenNodes = nodes))
    }

    @Test
    fun error() =
        captureScreen(
            "error",
            ready.copy(
                capture = CaptureState(CapturePhase.STOPPED, messages = 214),
                error = AppError.Storage("save capture"),
            ),
        )

    @Test
    fun content() =
        captureScreen(
            "content",
            ready.copy(capture = CaptureState(CapturePhase.STOPPED, messages = 214), isSaved = true),
        )

    // The report

    private fun captureReport(
        name: String,
        state: ReportUiState,
    ) = capture("report-$name") { ReportScreen(state, {}, ReportActions(), {}, Modifier.height(1_300.dp)) }

    private val lines =
        """
        ## PawTrace report, 2026-01-02T10:00:00Z

        App: 0.13.0 (13, release)
        Phone: Google Pixel 7
        Android: 14 (API 34)
        It has no places.

        ## Events

        2026-01-01T10:00:00Z INFO connection: Handshake
        2026-01-01T10:00:04Z INFO connection: Ready, firmware 2.7.11
        """.trimIndent().lines()

    @Test
    fun reportLoading() = captureReport("loading", ReportUiState())

    @Test
    fun report() = captureReport("saved", ReportUiState(lines, progress = ReportProgress.Saved("")))

    @Test
    fun reportFailure() {
        val error = ReportProgress.Failed(AppError.Storage("write file"))
        captureReport("failure", ReportUiState(lines, withPlaces = true, failedAt = Samples.START, error))
    }

    // The packets

    private fun capturePackets(
        name: String,
        state: PacketsUiState,
    ) = capture("packets-$name") { PacketsScreen(state, {}, {}, Modifier.height(1_100.dp)) }

    private val collar = NodeNum(0xA1B2C3D4)

    private val packets =
        listOf(
            PacketRecord(
                Samples.START,
                PacketDirection.RECEIVED,
                PacketKind.POSITION,
                port = 3,
                collar,
                destination = null,
                sizeBytes = 28,
                Reception(snr = -7.25f, rssi = -112, hopsAway = 1),
            ),
            PacketRecord(Samples.START, PacketDirection.SENT, PacketKind.ADMIN, 6, null, collar, sizeBytes = 12),
            PacketRecord(
                Samples.START,
                PacketDirection.RECEIVED,
                PacketKind.ENCRYPTED,
                port = null,
                NodeNum(8),
                NodeNum(9),
                sizeBytes = 51,
                Reception(snr = 5.5f, rssi = -71, hopsAway = 0),
            ),
        )

    @Test
    fun packetsLoading() = capturePackets("loading", PacketsUiState.Loading)

    @Test
    fun packetsEmpty() = capturePackets("empty", PacketsUiState.Content(emptyList()))

    @Test
    fun packets() {
        val filter = PacketFilter(PacketDirection.RECEIVED, node = collar)
        val names = mapOf(collar to "Nala")
        capturePackets("content", PacketsUiState.Content(packets, filter, names, isCut = true))
    }
}
