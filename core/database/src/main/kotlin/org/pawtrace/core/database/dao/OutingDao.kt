package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.OutingEntity
import org.pawtrace.core.database.entity.OutingSubjectEntity
import org.pawtrace.core.database.entity.OutingWithSubjects
import kotlin.time.Instant

@Dao
internal interface OutingDao {
    @Transaction
    @Query("SELECT * FROM outing ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<OutingWithSubjects>>

    @Transaction
    @Query("SELECT * FROM outing WHERE endedAt IS NULL LIMIT 1")
    fun observeActive(): Flow<OutingWithSubjects?>

    @Query("SELECT EXISTS (SELECT 1 FROM outing WHERE endedAt IS NULL)")
    suspend fun hasActive(): Boolean

    @Insert
    suspend fun insert(outing: OutingEntity)

    @Insert
    suspend fun insertSubjects(subjects: List<OutingSubjectEntity>)

    @Query("UPDATE outing SET endedAt = :at WHERE id = :id AND endedAt IS NULL")
    suspend fun finish(
        id: String,
        at: Instant,
    ): Int

    @Query("SELECT EXISTS (SELECT 1 FROM outing WHERE id = :id AND endedAt IS NULL)")
    suspend fun isActive(id: String): Boolean

    @Query("DELETE FROM outing WHERE id = :id")
    suspend fun delete(id: String): Int
}
