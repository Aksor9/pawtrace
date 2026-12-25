package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.LogRecord
import kotlin.time.Instant

/** What the app did and what went wrong (RNF-OBS-01). It stays in the phone, and outlives the app. */
public interface EventLog {
    /** Oldest first, and only the last ones. */
    public val events: Flow<List<LoggedEvent>>
}

/** @property record without secrets, because they are masked before anyone writes it (RNF-SEC-02). */
public data class LoggedEvent(
    public val at: Instant,
    public val record: LogRecord,
)
