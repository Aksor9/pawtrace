package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.ActivityStatsEntity
import org.pawtrace.core.database.entity.OutingWithSubjects
import org.pawtrace.core.database.entity.StatsWithOuting

@Dao
internal interface ActivityDao {
    @Query("SELECT * FROM activity_stats WHERE outingId = :outingId")
    fun observe(outingId: String): Flow<List<ActivityStatsEntity>>

    @Transaction
    @Query(
        "SELECT activity_stats.* FROM activity_stats JOIN outing ON outing.id = outingId " +
            "WHERE subjectId = :subjectId ORDER BY startedAt DESC",
    )
    fun observeOf(subjectId: String): Flow<List<StatsWithOuting>>

    /** The row of the user says that somebody computed it. */
    @Transaction
    @Query(
        "SELECT * FROM outing WHERE endedAt IS NOT NULL AND NOT EXISTS (SELECT 1 FROM activity_stats " +
            "WHERE outingId = outing.id AND subjectId IS NULL AND algorithmVersion = :version) " +
            "ORDER BY startedAt DESC",
    )
    fun observePending(version: Int): Flow<List<OutingWithSubjects>>

    @Query("SELECT revision FROM outing WHERE id = :outingId")
    suspend fun revisionOf(outingId: String): Long?

    @Insert
    suspend fun insert(rows: List<ActivityStatsEntity>)

    @Query("DELETE FROM activity_stats WHERE outingId = :outingId")
    suspend fun delete(outingId: String)

    @Query("UPDATE outing SET revision = revision + 1 WHERE id = :outingId")
    suspend fun touch(outingId: String)

    /** Something on which the activity depends has changed. */
    @Transaction
    suspend fun forget(outingId: String) {
        delete(outingId)
        touch(outingId)
    }
}
