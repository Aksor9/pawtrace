package org.pawtrace.feature.gateways

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.mesh.BluetoothState
import org.pawtrace.core.domain.mesh.ConnectionFailure
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.NearbyGateway
import org.pawtrace.core.domain.mesh.NodeSearch
import org.pawtrace.core.model.Gateway
import org.pawtrace.core.model.GatewayId
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum

class GatewaysScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val pocket = Gateway(GatewayId("1"), "T-Beam", GatewayTarget.Ble("24:6F:28:AA:BB:CC"), isDefault = true)
    private val home = Gateway(GatewayId("2"), "Home", GatewayTarget.Tcp("192.168.1.20", 4403))
    private val nearby =
        listOf(
            NearbyGateway(GatewayTarget.Ble("24:6F:28:AA:BB:CC"), "T-Beam_bbcc", rssi = -52),
            NearbyGateway(GatewayTarget.Ble("24:6F:28:11:22:33"), name = null, rssi = -91),
        )

    private fun captureScreen(
        name: String,
        state: GatewaysUiState,
    ) = capture(name) {
        GatewaysScreen(state, actions, {}, Modifier.height(760.dp))
    }

    private val actions = GatewaysActions({}, { _, _ -> }, {}, {})

    @Test
    fun loading() = captureScreen("loading", GatewaysUiState())

    @Test
    fun empty() = captureScreen("empty", GatewaysUiState(isLoading = false))

    @Test
    fun error() =
        captureScreen(
            "error",
            GatewaysUiState(
                isLoading = false,
                saved = listOf(SavedGateway(pocket, ConnectionState.Failed(ConnectionFailure.WRONG_PIN))),
                search = NodeSearch(error = AppError.BluetoothNotAllowed),
            ),
        )

    @Test
    fun setup() =
        capture("setup") {
            GatewaySetupScreen(GatewaysUiState(isLoading = false), actions, {}, Modifier.height(760.dp))
        }

    @Test
    fun setupDone() {
        val ready = ConnectionState.Ready(pocket.target, GatewayInfo(NodeNum(1), "2.7.15"))
        val state = GatewaysUiState(isLoading = false, saved = listOf(SavedGateway(pocket, ready)))
        capture("setup-done") { GatewaySetupScreen(state, actions, {}, Modifier.height(760.dp)) }
    }

    @Test
    fun untested() {
        val info = GatewayInfo(NodeNum(1), "2.99.0", isFirmwareUntested = true)
        val saved = SavedGateway(pocket, ConnectionState.Ready(pocket.target, info))
        captureScreen("untested", GatewaysUiState(isLoading = false, saved = listOf(saved)))
    }

    /** Anyone could connect to it. */
    @Test
    fun open() {
        val info = GatewayInfo(NodeNum(1), "2.7.15", bluetooth = BluetoothState.FACTORY_PIN)
        val saved = SavedGateway(pocket, ConnectionState.Ready(pocket.target, info))
        captureScreen("open", GatewaysUiState(isLoading = false, saved = listOf(saved)))
    }

    @Test
    fun content() =
        captureScreen(
            "content",
            GatewaysUiState(
                isLoading = false,
                saved =
                    listOf(
                        SavedGateway(pocket, ConnectionState.Ready(pocket.target, GatewayInfo(NodeNum(1), "2.7.15"))),
                        SavedGateway(home),
                    ),
                // While it searches, the progress moves for ever.
                search = NodeSearch(found = nearby),
            ),
        )
}
