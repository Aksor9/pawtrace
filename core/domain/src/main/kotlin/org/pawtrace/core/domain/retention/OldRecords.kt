package org.pawtrace.core.domain.retention

import org.pawtrace.core.common.AppResult
import kotlin.time.Instant

/** What the phone does not need for ever (SDD §10.4). */
public interface OldRecords {
    /**
     * Deletes some of those from before [before]: few enough for the rest of the app not to wait.
     *
     * @return how many. With 0 there are no more.
     */
    public suspend fun deleteSome(
        kind: RecordKind,
        before: Instant,
    ): AppResult<Int>
}

public enum class RecordKind {
    /** Outside the outings. The last one of each animal stays, because it can be the only trace of it. */
    POSITIONS,
    TELEMETRY,

    /** Only those that have ended. */
    COMMANDS,

    /** Outside the outings, and only those that have ended. */
    ALERTS,
}
