package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import org.junit.Test
import org.meshtastic.proto.ToRadio
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.WireFraming
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureRecorderTest {
    private val settings = InMemorySettingsRepository()
    private val walk = Capture.fixture("walk-2.7")

    private fun TestScope.recorder() = CaptureRecorder(Clock { START + currentTime.milliseconds }, settings)

    private fun node() = RecordedNode(walk.parts, pace = 100.milliseconds)

    /** What the engine of the SDK does: connect, ask for everything, and listen. */
    private suspend fun RadioTransport.play(messages: Int = walk.messages.size) {
        connect()
        listOf(CONFIG_DONE, NODES_DONE).forEach { request(it) }
        frames().take(messages).toList()
        disconnect()
    }

    private suspend fun RadioTransport.request(id: Int) {
        val message = ToRadio.ADAPTER.encode(ToRadio.Builder().apply { want_config_id = id }.build())
        val header = byteArrayOf(WireFraming.MAGIC_0, WireFraming.MAGIC_1, 0, message.size.toByte())
        send(Frame((header + message).toByteString()))
    }

    @Test
    fun `the capture is one that the tests can repeat, without secrets`() =
        runTest {
            val recorder = recorder()
            recorder.start()
            assertEquals(CaptureState(CapturePhase.WAITING), recorder.state.value)
            recorder.tap(node().transport()).play()
            recorder.stop()

            val text = recorder.read()
            val capture = Capture.parse(text)
            assertEquals(CaptureState(CapturePhase.STOPPED, walk.messages.size), recorder.state.value)
            assertEquals(START, capture.startedAt)
            assertEquals(walk.messages.mapNotNull { it.content.withoutSecrets() }, capture.messages.map { it.content })
            assertEquals(100, capture.messages.first().atMs)
        }

    @Test
    fun `it writes nothing until it is asked to, nor after the end`() =
        runTest {
            val recorder = recorder()
            recorder.tap(node().transport()).play()
            assertEquals("" to CaptureState(), recorder.read() to recorder.state.value)
            recorder.start()
            recorder.tap(node().transport()).play(messages = 2)
            recorder.stop()
            val text = recorder.read()
            recorder.tap(node().transport()).play()
            assertEquals(text, recorder.read())
            recorder.start()
            assertEquals("", recorder.read(), "The last one is forgotten")
        }

    @Test
    fun `it goes on after losing the connection`() =
        runTest {
            val recorder = recorder()
            recorder.start()
            repeat(2) { recorder.tap(node().transport()).play(messages = 3) }
            val lines = recorder.read().lines()
            assertEquals("# connected again", lines[4])
            assertEquals(6, Capture.parse(recorder.read()).messages.size)
        }

    @Test
    fun `it ends by itself when it is as long as the packet log can be`() =
        runTest {
            val limit = Defaults.RETENTION_PACKET_LOG_MAX.range.first
            settings.set(Defaults.RETENTION_PACKET_LOG_MAX, limit)
            val recorder = recorder()
            recorder.start()
            val many = listOf(walk.parts[0], walk.parts[1], List(limit) { walk.parts[2].first() })
            recorder.tap(RecordedNode(many).transport()).play(messages = limit + 5)
            assertEquals(CaptureState(CapturePhase.STOPPED, limit), recorder.state.value)
        }
}
