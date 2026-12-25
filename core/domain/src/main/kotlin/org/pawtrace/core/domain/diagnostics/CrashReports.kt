package org.pawtrace.core.domain.diagnostics

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

/** What is left of a failure that closed the app (SDD §17.5). Nobody but the user can take it out of the phone. */
public interface CrashReports {
    /** The last one, or `null` if the app has never failed. */
    public val last: Flow<CrashReport?>

    /** The user knows about it, whatever they did with it. The app does not mention it again. */
    public suspend fun markSeen()
}

public data class CrashReport(
    public val at: Instant,
    /** That of the app when it failed, because it can be another one now. */
    public val version: String,
    /** Without secrets. */
    public val stackTrace: String,
    public val isSeen: Boolean = false,
)
