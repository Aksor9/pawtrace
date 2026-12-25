package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.PositionFixEntity
import kotlin.time.Instant

/** The past positions of an animal, an outing or a node. */
@Dao
internal interface TrackDao {
    @Query("SELECT * FROM position_fix WHERE subjectId = :subjectId AND fixTime >= :since ORDER BY fixTime, id")
    fun observeTrack(
        subjectId: String,
        since: Instant,
    ): Flow<List<PositionFixEntity>>

    @Query("SELECT * FROM position_fix WHERE outingId = :outingId ORDER BY fixTime, id")
    fun observeOuting(outingId: String): Flow<List<PositionFixEntity>>

    @Query("SELECT MAX(id) FROM position_fix WHERE outingId = :outingId")
    fun observeLastOf(outingId: String): Flow<Long?>

    @Query("SELECT * FROM position_fix WHERE outingId = :outingId AND id > :after ORDER BY id")
    suspend fun ofOuting(
        outingId: String,
        after: Long,
    ): List<PositionFixEntity>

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

    @Query("SELECT * FROM position_fix WHERE nodeNum = :nodeNum ORDER BY fixTime DESC, id DESC LIMIT :limit")
    suspend fun recent(
        nodeNum: Long,
        limit: Int,
    ): List<PositionFixEntity>

    /** From the last one before [since] on. */
    @Query(
        "SELECT * FROM position_fix WHERE nodeNum = :nodeNum AND fixTime >= COALESCE(" +
            "(SELECT MAX(fixTime) FROM position_fix WHERE nodeNum = :nodeNum AND fixTime < :since), :since) " +
            "ORDER BY fixTime DESC, id DESC",
    )
    suspend fun recentSince(
        nodeNum: Long,
        since: Instant,
    ): List<PositionFixEntity>
}
