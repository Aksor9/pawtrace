package org.pawtrace.core.domain.ingestion

import org.pawtrace.core.domain.mesh.IgnoredReason

/** What happened to a position. */
public enum class PositionOutcome {
    /** Stored. Without a subject that wears the node, it replaces the previous one (SDD §15.3). */
    STORED,

    /** Stored without a subject, because it came through a channel of other people. */
    FOREIGN_CHANNEL,

    /** It adds nothing to what is already stored. */
    DUPLICATE,

    /** It has no coordinates or no time. */
    INVALID,

    /** The storage failed, so the position is lost. */
    FAILED,
}

/** Counters for the diagnostics, from the start of the process. */
public data class IngestionStatistics(
    public val positions: Map<PositionOutcome, Long> = emptyMap(),
    public val ignored: Map<IgnoredReason, Long> = emptyMap(),
) {
    internal fun plus(outcome: PositionOutcome) = copy(positions = positions.increment(outcome))

    internal fun plus(reason: IgnoredReason) = copy(ignored = ignored.increment(reason))
}

private fun <K> Map<K, Long>.increment(key: K): Map<K, Long> = this + (key to (this[key] ?: 0) + 1)
