package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.ToRadio
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.WireFraming
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketKind
import org.pawtrace.core.domain.diagnostics.PacketRecord
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Reception
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What the diagnostics see go by (RF-DIA-01). */
@OptIn(ExperimentalCoroutinesApi::class)
class PacketWatchTest {
    private val seen = mutableListOf<PacketRecord>()

    private fun TestScope.watch() =
        PacketWatch(Clock { START + currentTime.milliseconds }).also { watch ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { watch.packets.collect { seen += it } }
        }

    private fun frameOf(message: ByteArray): Frame {
        val length = byteArrayOf((message.size shr 8).toByte(), message.size.toByte())
        return Frame((byteArrayOf(WireFraming.MAGIC_0, WireFraming.MAGIC_1) + length + message).toByteString())
    }

    private suspend fun RadioTransport.send(change: ToRadio.Builder.() -> Unit) =
        send(frameOf(ToRadio.ADAPTER.encode(ToRadio.Builder().apply(change).build())))

    private fun said(
        port: PortNum,
        text: ByteArray,
    ) = Data
        .Builder()
        .apply {
            portnum = port
            payload = text.toByteString()
        }.build()

    private fun packet(change: MeshPacket.Builder.() -> Unit) = MeshPacket.Builder().apply(change).build()

    @Test
    fun `it tells every packet that arrives, and nothing else`() =
        runTest {
            val collar =
                packet {
                    from = -2
                    to = -1
                    decoded = said(PortNum.POSITION_APP, ByteArray(20))
                    rx_time = (START - 5.seconds).epochSeconds.toInt()
                    rx_snr = 6.25f
                    rx_rssi = -71
                    hop_start = 3
                    hop_limit = 2
                }
            val foreign =
                packet {
                    from = 8
                    to = 9
                    encrypted = ByteArray(33).toByteString()
                    rx_rssi = -120
                    rx_snr = -11f
                }
            val nobody = packet { decoded = said(PortNum.TEXT_MESSAGE_APP, "hi".encodeToByteArray()) }
            val rest = listOf(collar, foreign, nobody).map { FromRadio.Builder().apply { packet = it }.build() }
            val walk = Capture.fixture("walk-2.7")
            val node = RecordedNode(listOf(walk.parts[0], walk.parts[1], rest))
            val transport = watch().tap(node.transport())
            transport.connect()
            listOf(CONFIG_DONE, NODES_DONE).forEach { id -> transport.send { want_config_id = id } }
            transport.frames().take(walk.parts[0].size + walk.parts[1].size + rest.size).toList()
            transport.disconnect()

            val received = PacketDirection.RECEIVED
            val heard = Reception(6.25f, -71, hopsAway = 1)
            val expected =
                listOf(
                    PacketRecord(
                        START - 5.seconds,
                        received,
                        PacketKind.POSITION,
                        port = 3,
                        NodeNum(0xFFFF_FFFE),
                        destination = null,
                        sizeBytes = 20,
                        heard,
                    ),
                    PacketRecord(
                        START,
                        received,
                        PacketKind.ENCRYPTED,
                        port = null,
                        NodeNum(8),
                        NodeNum(9),
                        sizeBytes = 33,
                        Reception(-11f, -120),
                    ),
                )
            assertEquals(expected, seen)
        }

    @Test
    fun `it tells what the app sends, without its number`() =
        runTest {
            val node = RecordedNode(Capture.fixture("walk-2.7").parts)
            val transport = watch().tap(node.transport())
            transport.connect()
            transport.send {
                packet =
                    packet {
                        to = 7
                        decoded = said(PortNum.ADMIN_APP, ByteArray(12))
                    }
            }
            val port = PortNum.ADMIN_APP.value
            val expected =
                PacketRecord(START, PacketDirection.SENT, PacketKind.ADMIN, port, null, NodeNum(7), sizeBytes = 12)
            assertEquals(listOf(expected), seen)
            assertEquals(1, node.packets.size, "The node gets it all the same")
            transport.disconnect()
        }
}
