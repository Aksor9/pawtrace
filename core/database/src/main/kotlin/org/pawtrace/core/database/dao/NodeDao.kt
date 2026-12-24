package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.NodeAssignmentEntity
import org.pawtrace.core.database.entity.NodeEntity
import kotlin.time.Instant

@Dao
internal interface NodeDao {
    @Query("SELECT * FROM node ORDER BY nodeNum")
    fun observeNodes(): Flow<List<NodeEntity>>

    @Query("SELECT * FROM node WHERE nodeNum = :nodeNum")
    suspend fun find(nodeNum: Long): NodeEntity?

    @Upsert
    suspend fun upsert(node: NodeEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(node: NodeEntity)

    @Query("UPDATE node SET hidden = :hidden WHERE nodeNum = :nodeNum")
    suspend fun setHidden(
        nodeNum: Long,
        hidden: Boolean,
    ): Int

    @Query("SELECT * FROM node_assignment ORDER BY assignedAt, id")
    fun observeAssignments(): Flow<List<NodeAssignmentEntity>>

    @Query("SELECT subjectId FROM node_assignment WHERE nodeNum = :nodeNum AND unassignedAt IS NULL")
    suspend fun subjectOf(nodeNum: Long): String?

    @Insert
    suspend fun insert(assignment: NodeAssignmentEntity)

    @Query("DELETE FROM position_fix WHERE subjectId IS NULL AND rxTime < :before")
    suspend fun deletePositionsWithoutSubject(before: Instant)

    /** Its positions and its telemetry go with each one. */
    @Query(
        "DELETE FROM node WHERE hidden = 0 AND (lastHeardAt IS NULL OR lastHeardAt < :before) " +
            "AND nodeNum NOT IN (:kept) AND nodeNum NOT IN (SELECT nodeNum FROM node_assignment)",
    )
    suspend fun deleteNeverAssigned(
        before: Instant,
        kept: List<Long>,
    )

    /** Ends what the node or the subject have now. */
    @Query(
        "UPDATE node_assignment SET unassignedAt = :at " +
            "WHERE unassignedAt IS NULL AND (nodeNum = :nodeNum OR subjectId = :subjectId)",
    )
    suspend fun endAssignments(
        nodeNum: Long,
        subjectId: String?,
        at: Instant,
    ): Int
}
