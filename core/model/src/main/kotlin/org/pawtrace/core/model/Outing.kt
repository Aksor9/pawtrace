package org.pawtrace.core.model

import kotlin.time.Instant

/** A tracking session. Only one can be active at a time (REV-09). */
public data class Outing(
    public val id: OutingId,
    public val name: String,
    public val startedAt: Instant,
    public val endedAt: Instant? = null,
    public val subjects: Set<SubjectId> = emptySet(),
    public val notes: String = "",
    /** The one that the user carries, so that the app goes on with it if its process dies. */
    public val gatewayId: GatewayId? = null,
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(endedAt == null || endedAt >= startedAt) { "Ends before it starts" }
    }

    public val isActive: Boolean
        get() = endedAt == null
}
