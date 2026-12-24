package org.pawtrace.core.model

import kotlin.time.Instant

/** A part of an outing in which the app was not running, so nobody knows what happened (REV-19). */
public data class TrackingGap(
    public val startedAt: Instant,
    /** Null while the app has not reached the gateway again. */
    public val endedAt: Instant? = null,
) {
    init {
        require(endedAt == null || endedAt >= startedAt) { "Ends before it starts" }
    }
}
