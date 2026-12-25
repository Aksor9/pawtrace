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
    /** What the user left out of the activity (RF-EST-10). The positions stay. */
    public val cut: OutingCut = OutingCut(),
) {
    init {
        require(name.isNotBlank()) { "Blank name" }
        require(endedAt == null || endedAt >= startedAt) { "Ends before it starts" }
    }

    public val isActive: Boolean
        get() = endedAt == null

    /** What counts for the activity, until [now] if it goes on. */
    public fun periodAt(now: Instant): ClosedRange<Instant> {
        val start = cut.from ?: startedAt
        return start..maxOf(start, cut.until ?: endedAt ?: now)
    }
}

public data class OutingCut(
    /** Before this it was not a walk yet, such as the way by car. */
    public val from: Instant? = null,
    public val until: Instant? = null,
    /** Those that take part, but whose activity does not count. */
    public val subjects: Set<SubjectId> = emptySet(),
) {
    init {
        require(from == null || until == null || from <= until) { "Ends before it starts" }
    }
}
