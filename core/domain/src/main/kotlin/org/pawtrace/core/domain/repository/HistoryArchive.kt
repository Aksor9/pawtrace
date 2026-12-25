package org.pawtrace.core.domain.repository

import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.model.UserTrackPoint

/** What has happened until now, to take it to another phone in pieces: all of it does not fit in the memory. */
public interface HistoryArchive {
    /** Oldest first. */
    public suspend fun outings(): AppResult<List<PastOuting>>

    /**
     * Those of the animals, in the order in which they were stored.
     *
     * @param after what the previous page says, or `null` for the first one.
     */
    public suspend fun positions(after: Long?): AppResult<HistoryPage<PositionFix>>

    /** Where the user went, in the order in which it was stored. The same as [positions]. */
    public suspend fun userTrack(after: Long?): AppResult<HistoryPage<UserTrackPoint>>

    /** Adds those that are not here. Their animals have to be here before. */
    public suspend fun addOutings(outings: List<PastOuting>): AppResult<Unit>

    /**
     * Adds those that are not here, without any other effect: nobody has heard them now. Those of an animal
     * that does not exist are left out.
     */
    public suspend fun addPositions(fixes: List<PositionFix>): AppResult<Unit>

    /** Adds those that are not here. Those of an outing that does not exist are left out. */
    public suspend fun addUserTrack(points: List<UserTrackPoint>): AppResult<Unit>
}

public data class PastOuting(
    public val outing: Outing,
    /** The furthest that each animal was from the user, in metres. */
    public val farthest: Map<SubjectId, Double> = emptyMap(),
    public val gaps: List<TrackingGap> = emptyList(),
)

public data class HistoryPage<T>(
    public val items: List<T>,
    /** Where the next page starts, or `null` if this is the last one. */
    public val next: Long?,
)
