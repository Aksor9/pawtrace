package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant

/** Every position received. They are written before anyone sees them (RNF-REL-01). */
public interface PositionRepository {
    /**
     * The most recent position of each subject that has one, by [PositionFix.fixTime]. It is not
     * always the last one that arrived.
     */
    public val latest: Flow<Map<SubjectId, PositionFix>>

    /** The most recent position of each node that has one, whether it is on a subject or not. */
    public val latestByNode: Flow<Map<NodeNum, PositionFix>>

    /** Positions of a subject from [since] on, oldest first. */
    public fun track(
        subjectId: SubjectId,
        since: Instant,
    ): Flow<List<PositionFix>>

    /** All those of an outing, oldest first. */
    public fun ofOuting(id: OutingId): Flow<List<PositionFix>>

    /** First those that an outing already has, maybe none, and then only the new ones, as they arrive. */
    public fun arrivals(id: OutingId): Flow<List<PositionFix>>

    /** The most recent position of a node, whether it is on a subject or not. */
    public fun latestOf(num: NodeNum): Flow<PositionFix?>

    /** The last [limit] positions of a node, newest first. */
    public suspend fun recent(
        num: NodeNum,
        limit: Int,
    ): AppResult<List<PositionFix>>

    /**
     * The positions of a node from [since] on and the last one before it, which says where the node was then.
     * Newest first.
     */
    public suspend fun recentSince(
        num: NodeNum,
        since: Instant,
    ): AppResult<List<PositionFix>>

    /**
     * Stores the position and updates when and how its node was last heard, in one transaction. One of
     * [PositionSource.NODEDB] does not count as hearing the node (REV-04).
     *
     * Only the most recent position without a subject is kept of each node, because it can belong to
     * other people (SDD §15.3).
     *
     * @return whether it was new. A duplicate has the packet ID of another position of the same node or, if
     *   it has none, the fix time and the coordinates of any other, because the node database repeats what
     *   was already received by radio. A position without a subject is not new either if there is a more
     *   recent one of the same kind.
     */
    public suspend fun ingest(fix: PositionFix): AppResult<Boolean>
}
