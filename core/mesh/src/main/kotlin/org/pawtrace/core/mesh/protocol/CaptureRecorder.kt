package org.pawtrace.core.mesh.protocol

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.meshtastic.proto.FromRadio
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.WireFraming
import org.pawtrace.core.common.Clock
import org.pawtrace.core.domain.diagnostics.CapturePhase
import org.pawtrace.core.domain.diagnostics.CaptureState
import org.pawtrace.core.domain.diagnostics.TrafficCapture
import org.pawtrace.core.domain.repository.SettingsRepository
import org.pawtrace.core.domain.settings.Defaults
import java.io.IOException
import kotlin.time.Instant

/** Writes the captures in the format of the test fixtures (`core/mesh/src/test/resources/fixtures/README.md`). */
internal class CaptureRecorder(
    private val clock: Clock,
    private val settings: SettingsRepository,
) : TrafficCapture,
    TransportTap {
    private val lock = Mutex()
    private val lines = mutableListOf<String>()
    private var startedAt: Instant? = null
    private var limit = 0
    private val mutableState = MutableStateFlow(CaptureState())

    override val state: StateFlow<CaptureState> = mutableState.asStateFlow()

    override suspend fun start() {
        val size = settings.settings.first()[Defaults.RETENTION_PACKET_LOG_MAX]
        lock.withLock {
            lines.clear()
            startedAt = null
            limit = size
            mutableState.value = CaptureState(CapturePhase.WAITING)
        }
    }

    override suspend fun stop() = lock.withLock { show(CapturePhase.STOPPED) }

    override suspend fun read(): String = lock.withLock { lines.joinToString("") { "$it\n" } }

    /** The same transport, with everything that arrives also written here. */
    override fun tap(transport: RadioTransport): RadioTransport =
        object : RadioTransport by transport {
            override suspend fun connect() {
                onConnecting()
                transport.connect()
            }

            override fun frames(): Flow<Frame> = transport.frames().onEach { onFrame(it) }
        }

    private suspend fun onConnecting() =
        lock.withLock {
            when (mutableState.value.phase) {
                CapturePhase.STOPPED -> {}

                CapturePhase.WAITING -> {
                    startedAt = clock.now().also { lines += "# started $it" }
                    show(CapturePhase.RUNNING)
                }

                CapturePhase.RUNNING -> {
                    lines += "# connected again"
                }
            }
        }

    private suspend fun onFrame(frame: Frame) =
        lock.withLock {
            val start = startedAt
            if (start != null && mutableState.value.phase == CapturePhase.RUNNING) {
                val message = frame.bytes.substring(WireFraming.HEADER_SIZE)
                val kept =
                    try {
                        FromRadio.ADAPTER.decode(message).withoutSecrets()
                    } catch (_: IOException) {
                        null
                    }
                val time = (clock.now() - start).inWholeMilliseconds
                lines +=
                    if (kept == null) {
                        "# $time left out, ${message.size} bytes"
                    } else {
                        "$time ${FromRadio.ADAPTER.encodeByteString(kept).base64()}"
                    }
                val messages = mutableState.value.messages + 1
                show(if (messages < limit) CapturePhase.RUNNING else CapturePhase.STOPPED, messages)
            }
        }

    private fun show(
        phase: CapturePhase,
        messages: Int = mutableState.value.messages,
    ) {
        mutableState.value = CaptureState(phase, messages)
    }
}
