package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import org.pawtrace.core.database.entity.OutingEntity
import org.pawtrace.core.database.entity.OutingGapEntity
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.OutingWithSubjects
import org.pawtrace.core.database.entity.PositionFixEntity

/** The history that goes to another phone, or comes from it. */
@Dao
internal interface ArchiveDao {
    @Transaction
    @Query("SELECT * FROM outing ORDER BY startedAt")
    suspend fun outings(): List<OutingWithSubjects>

    @Query("SELECT * FROM outing_gap ORDER BY startedAt")
    suspend fun gaps(): List<OutingGapEntity>

    /** By the primary key, so each page costs the same. */
    @Query("SELECT * FROM position_fix WHERE id > :after AND subjectId IS NOT NULL ORDER BY id LIMIT :limit")
    suspend fun positions(
        after: Long,
        limit: Int,
    ): List<PositionFixEntity>

    @Query("SELECT id FROM subject")
    suspend fun subjectIds(): List<String>

    @Query("SELECT id FROM outing")
    suspend fun outingIds(): List<String>

    @Insert
    suspend fun addOutings(outings: List<OutingEntity>)

    @Insert
    suspend fun addSubjects(subjects: List<OutingSubjectEntity>)

    @Insert
    suspend fun addGaps(gaps: List<OutingGapEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPositions(fixes: List<PositionFixEntity>)
}
