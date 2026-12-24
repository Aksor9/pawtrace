package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.NodeAssignmentEntity
import kotlin.time.Instant

/** Who wears each node, and with which key the user trusts it (SDD §15.2). */
@Dao
internal interface NodeAssignmentDao {
    @Query("SELECT * FROM node_assignment ORDER BY assignedAt, id")
    fun observeAll(): Flow<List<NodeAssignmentEntity>>

    @Query("SELECT * FROM node_assignment WHERE nodeNum = :nodeNum AND unassignedAt IS NULL")
    suspend fun active(nodeNum: Long): NodeAssignmentEntity?

    /** For the first key that the node says. */
    @Query(
        "UPDATE node_assignment SET publicKey = :key " +
            "WHERE nodeNum = :nodeNum AND unassignedAt IS NULL AND publicKey IS NULL",
    )
    suspend fun pinKey(
        nodeNum: Long,
        key: String,
    )

    /** For a key with which the user has never trusted the node. */
    @Query(
        "UPDATE node_assignment SET newKey = :key WHERE nodeNum = :nodeNum AND unassignedAt IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM node_assignment WHERE nodeNum = :nodeNum AND publicKey = :key)",
    )
    suspend fun flagKey(
        nodeNum: Long,
        key: String,
    )

    /** At most one, because only the last position without a subject is kept of each node. */
    @Query(
        "UPDATE position_fix SET subjectId = :subjectId " +
            "WHERE nodeNum = :nodeNum AND subjectId IS NULL AND rxTime >= :since",
    )
    suspend fun attributeWaitingPosition(
        nodeNum: Long,
        subjectId: String,
        since: Instant,
    )

    @Insert
    suspend fun insert(assignment: NodeAssignmentEntity)

    /** Ends what the node or the subject have now. */
    @Query(
        "UPDATE node_assignment SET unassignedAt = :at " +
            "WHERE unassignedAt IS NULL AND (nodeNum = :nodeNum OR subjectId = :subjectId)",
    )
    suspend fun end(
        nodeNum: Long,
        subjectId: String?,
        at: Instant,
    ): Int
}
