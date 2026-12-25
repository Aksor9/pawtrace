package org.pawtrace.feature.subjects

import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.designsystem.testing.ScreenshotTest
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.nodes.Candidate
import org.pawtrace.core.domain.nodes.KnownNode
import org.pawtrace.core.domain.nodes.NodeFilter
import org.pawtrace.core.domain.nodes.NodeOrder
import org.pawtrace.core.domain.nodes.NodeSelection
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PublicKey
import org.pawtrace.feature.subjects.nodes.NodeItem
import org.pawtrace.feature.subjects.nodes.NodeLinks
import org.pawtrace.feature.subjects.nodes.NodeScreen
import org.pawtrace.feature.subjects.nodes.NodeSheet
import org.pawtrace.feature.subjects.nodes.NodeUiState
import org.pawtrace.feature.subjects.nodes.NodesScreen
import org.pawtrace.feature.subjects.nodes.NodesUiState
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class NodesScreenshotTest(
    variant: Variant,
) : ScreenshotTest(variant) {
    private val worn =
        NodeItem(
            KnownNode(Node(NodeNum(1), longName = "Collar 1", batteryPct = 82, lastSnr = 4.5f), Animals.nala),
            heardAgo = 20.seconds,
            positionAge = 45.seconds,
        )
    private val spare =
        NodeItem(
            KnownNode(Node(NodeNum(2), longName = "Collar 2", batteryPct = 12, lastSnr = -7.25f)),
            heardAgo = 5.hours,
            isBatteryLow = true,
        )
    private val own = NodeItem(KnownNode(Node(NodeNum(3), longName = "Pocket"), isGateway = true), heardAgo = 1.minutes)
    private val loaded =
        NodesUiState(isLoading = false, heardWithinMin = Defaults.UI_NODES_HEARD_WITHIN_MIN.default)

    private fun captureList(
        name: String,
        state: NodesUiState,
    ) = capture(name) { NodesScreen(state, {}, {}, {}, Modifier.height(640.dp)) }

    private fun captureNode(
        name: String,
        state: NodeUiState,
    ) = capture(name) { NodeScreen(state, {}, NodeLinks({}, {}, {}), Modifier.height(640.dp)) }

    @Test
    fun nodesLoading() = captureList("nodes-loading", NodesUiState())

    @Test
    fun nodesEmpty() = captureList("nodes-empty", loaded)

    @Test
    fun nodes() = captureList("nodes", loaded.copy(nodes = listOf(worn, own, spare)))

    @Test
    fun nodesFiltered() {
        val selection = NodeSelection(setOf(NodeFilter.UNASSIGNED), NodeOrder.SIGNAL)
        captureList("nodes-filtered", loaded.copy(nodes = listOf(spare), selection = selection, hasOthers = true))
    }

    @Test
    fun nodesNoMatch() {
        val selection = NodeSelection(setOf(NodeFilter.WITH_GPS))
        captureList("nodes-no-match", loaded.copy(selection = selection, hasOthers = true))
    }

    @Test
    fun node() = captureNode("node", NodeUiState(worn, listOf(Candidate(Animals.nala, worn.known))))

    @Test
    fun nodeSheet() {
        val node =
            worn.known.node.copy(
                hwModel = "TRACKER_T1000_E",
                role = "TRACKER",
                lastRssi = -87,
                hopsAway = 0,
                publicKey = PublicKey("q83vEjRWeJCrze8SNFZ4kKvN7xI0VniQq83vEjRWeJA="),
            )
        val item = worn.copy(known = worn.known.copy(node = node))
        val hardware = runBlocking { JsonHardwareRegistry().capabilitiesOf(node.hwModel) }.getOrNull()
        capture("node-sheet") { NodeSheet(item, checkNotNull(hardware)) }
    }

    @Test
    fun nodeNewKey() {
        val suspect = worn.copy(known = worn.known.copy(isSuspect = true))
        captureNode("node-new-key", NodeUiState(suspect, listOf(Candidate(Animals.nala, suspect.known))))
    }

    @Test
    fun nodeError() = captureNode("node-error", NodeUiState(spare, error = AppError.Storage("")))
}
