package org.pawtrace.feature.diagnostics

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum

class DiagnosticsScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val ready = DiagnosticsUiState(isLoading = false, hasGateway = true)

    private fun captureScreen(
        name: String,
        state: DiagnosticsUiState,
    ) = capture(name) { DiagnosticsScreen(state, {}, {}, {}, Modifier.height(760.dp)) }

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
}
