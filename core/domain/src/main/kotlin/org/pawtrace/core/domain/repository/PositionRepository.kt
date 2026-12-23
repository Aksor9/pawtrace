package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.NodeNum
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

    /** Positions of a subject from [since] on, oldest first. */
    public fun track(
        subjectId: SubjectId,
        since: Instant,
    ): Flow<List<PositionFix>>

    /** The last [limit] positions of a node, newest first. */
    public suspend fun recent(
        num: NodeNum,
        limit: Int,
    ): AppResult<List<PositionFix>>

    /**
     * Stores the position and updates when and how its node was last heard, in one transaction. One of
     * [PositionSource.NODEDB] does not count as hearing the node (REV-04).
     *
     * @return whether it was new. A duplicate has the packet ID of another position of the same node or, if
     *   it has none, the fix time and the coordinates of any other, because the node database repeats what
     *   was already received by radio.
     */
    public suspend fun ingest(fix: PositionFix): AppResult<Boolean>
}
