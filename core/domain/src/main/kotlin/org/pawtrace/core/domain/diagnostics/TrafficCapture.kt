package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps what the gateway sends in one or more connections, so that the tests can repeat it without a radio
 * (SDD §16.1). What is kept has no secrets, no places and no words of anyone (P8). It is only in memory.
 */
public interface TrafficCapture {
    public val state: StateFlow<CaptureState>

    /**
     * Forgets the last capture and waits for the next connection: the gateway introduces itself only at
     * the beginning of each one. Whoever calls this has to ask for that connection.
     */
    public suspend fun start()

    public suspend fun stop()

    /** What there is until now, as text. */
    public suspend fun read(): String
}

public data class CaptureState(
    val phase: CapturePhase = CapturePhase.STOPPED,
    val messages: Int = 0,
)

public enum class CapturePhase {
    /** There can be a finished capture. */
    STOPPED,

    /** For the next connection. */
    WAITING,
    RUNNING,
}
