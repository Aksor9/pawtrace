package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.PositionFixEntity
import kotlin.time.Instant

@Dao
internal interface PositionDao {
    /** The new row, or -1 if the position was already there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(fix: PositionFixEntity): Long

    @Query(
        "SELECT EXISTS(SELECT 1 FROM position_fix WHERE nodeNum = :nodeNum AND fixTime = :fixTime " +
            "AND latE7 = :latE7 AND lonE7 = :lonE7)",
    )
    suspend fun exists(
        nodeNum: Long,
        fixTime: Instant,
        latE7: Int,
        lonE7: Int,
    ): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM position_fix WHERE nodeNum = :nodeNum AND fixTime > :fixTime " +
            "AND subjectId IS NULL)",
    )
    suspend fun hasNewerWithoutSubject(
        nodeNum: Long,
        fixTime: Instant,
    ): Boolean

    @Query("DELETE FROM position_fix WHERE nodeNum = :nodeNum AND subjectId IS NULL AND id != :keptId")
    suspend fun deleteOthersWithoutSubject(
        nodeNum: Long,
        keptId: Long,
    )

    /** One index lookup per subject, whatever the size of the history. */
    @Query(
        "SELECT p.* FROM subject s INNER JOIN position_fix p ON p.id = " +
            "(SELECT id FROM position_fix WHERE subjectId = s.id ORDER BY fixTime DESC, id DESC LIMIT 1)",
    )
    fun observeLatest(): Flow<List<PositionFixEntity>>

    /** As [observeLatest], for each node. */
    @Query(
        "SELECT p.* FROM node n INNER JOIN position_fix p ON p.id = " +
            "(SELECT id FROM position_fix WHERE nodeNum = n.nodeNum ORDER BY fixTime DESC, id DESC LIMIT 1)",
    )
    fun observeLatestByNode(): Flow<List<PositionFixEntity>>

    @Query("SELECT * FROM position_fix WHERE subjectId = :subjectId AND fixTime >= :since ORDER BY fixTime, id")
    fun observeTrack(
        subjectId: String,
        since: Instant,
    ): Flow<List<PositionFixEntity>>

    @Query("SELECT * FROM position_fix WHERE outingId = :outingId ORDER BY fixTime, id")
    fun observeOuting(outingId: String): Flow<List<PositionFixEntity>>

    /** Those that no other outing has. */
    @Query(
        "UPDATE position_fix SET outingId = :outingId " +
            "WHERE subjectId IN (:subjectIds) AND fixTime >= :since AND outingId IS NULL",
    )
    suspend fun addToOuting(
        outingId: String,
        subjectIds: List<String>,
        since: Instant,
    )

    @Query("SELECT * FROM position_fix WHERE nodeNum = :nodeNum ORDER BY fixTime DESC, id DESC LIMIT 1")
    fun observeLatestOf(nodeNum: Long): Flow<PositionFixEntity?>

    @Query("SELECT * FROM position_fix WHERE nodeNum = :nodeNum ORDER BY fixTime DESC, id DESC LIMIT :limit")
    suspend fun recent(
        nodeNum: Long,
        limit: Int,
    ): List<PositionFixEntity>
}
