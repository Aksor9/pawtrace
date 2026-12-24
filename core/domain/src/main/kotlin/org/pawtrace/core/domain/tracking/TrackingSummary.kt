package org.pawtrace.core.domain.tracking

import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.mesh.ConnectionState

/** The least that the user has to know without opening the app. */
public data class TrackingSummary(
    public val connection: ConnectionState = ConnectionState.Idle,
    /** Animals with a recent position, of the [total]. */
    public val live: Int = 0,
    public val total: Int = 0,
) {
    public companion object {
        public fun of(
            connection: ConnectionState,
            animals: List<SubjectStatus>,
        ): TrackingSummary = TrackingSummary(connection, animals.count { it.freshness == Freshness.LIVE }, animals.size)
    }
}
