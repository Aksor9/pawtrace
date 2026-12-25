package org.pawtrace.feature.diagnostics

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.pawtrace.core.designsystem.theme.PawTraceTheme
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPacketLog
import org.pawtrace.feature.diagnostics.packets.PacketsRoute
import org.pawtrace.feature.diagnostics.packets.PacketsViewModel
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** RF-DIA-01. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h1600dp")
class PacketsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val log = InMemoryPacketLog()
    private val nodes = InMemoryNodeRepository()
    private val collar = NodeNum(0xA1B2C3D4)
    private val position =
        PacketRecord(
            Samples.START,
            PacketDirection.RECEIVED,
            PacketKind.POSITION,
            port = 3,
            collar,
            destination = null,
            sizeBytes = 28,
            Reception(-7.25f, -112, hopsAway = 1),
        )
    private val order =
        PacketRecord(Samples.START + 5.seconds, PacketDirection.SENT, PacketKind.ADMIN, 6, null, collar, sizeBytes = 1)
    private val foreign =
        PacketRecord(
            Samples.START + 9.seconds,
            PacketDirection.RECEIVED,
            PacketKind.ENCRYPTED,
            port = null,
            NodeNum(8),
            destination = null,
            sizeBytes = 51,
        )

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    private fun add(vararg packets: PacketRecord) = runBlocking { packets.forEach { log.add(it, keep = 9_999) } }

    private fun open() {
        runBlocking { nodes.update(Node(collar, longName = "Nala's collar")) }
        val viewModel = PacketsViewModel(log, nodes)
        compose.setContent { PawTraceTheme { PacketsRoute({}, viewModel = viewModel) } }
        compose.waitForIdle()
    }

    private fun chip(text: String) = compose.onNode(hasText(text) and hasClickAction())

    /** The way of a packet is what tells it from the others. */
    private fun assertShown(vararg packets: PacketRecord) {
        val own = text(R.string.packet_own)
        val all = text(R.string.packet_all)
        val ways =
            mapOf(
                position to text(R.string.packet_way, "Nala's collar", all),
                order to text(R.string.packet_way, own, "Nala's collar"),
                foreign to text(R.string.packet_way, "!00000008", all),
            )
        ways.forEach { (packet, way) ->
            compose.onAllNodesWithText(way).assertCountEquals(if (packet in packets) 1 else 0)
        }
    }

    @Test
    fun `each packet says who, to whom and how it was heard`() {
        open()
        compose.onNodeWithText(text(R.string.packets_empty)).assertIsDisplayed()
        add(position, order, foreign)
        compose.waitForIdle()
        assertShown(position, order, foreign)
        val size = context.resources.getQuantityString(R.plurals.packet_size, 28, 28)
        val hops = context.resources.getQuantityString(R.plurals.packet_hops, 1, 1)
        val details = listOf(size, hops, text(R.string.packet_port, 3), "-112 dBm", "SNR -7.3 dB")
        compose.onNode(details.map { hasText(it) }.reduce { all, one -> all and one }).assertIsDisplayed()
    }

    @Test
    fun `the user can leave only some of them`() {
        add(position, order, foreign)
        open()
        chip(text(R.string.packet_sent)).performClick().assertIsSelected()
        assertShown(order)
        chip(text(R.string.packet_encrypted)).performClick()
        compose.onNodeWithText(text(R.string.packets_none)).assertIsDisplayed()
        chip(text(R.string.packet_sent)).performClick().assertIsNotSelected()
        assertShown(foreign)
        chip(text(R.string.packet_encrypted)).performClick()

        chip(text(R.string.packets_node)).performClick()
        chip("Nala's collar").performClick()
        assertShown(position, order)
        chip("Nala's collar").performClick()
        assertShown(position, order, foreign)
    }

    @Test
    fun `it says that there are more`() {
        add(*Array(501) { foreign })
        open()
        val end = hasText(text(R.string.packets_cut))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(end)
        compose.onNode(end).assertIsDisplayed()
    }
}
