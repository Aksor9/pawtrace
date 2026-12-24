package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.SubjectEntity

@Dao
internal interface SubjectDao {
    @Query("SELECT * FROM subject ORDER BY name")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Upsert
    suspend fun upsert(subject: SubjectEntity)

    @Query("DELETE FROM subject WHERE id = :id")
    suspend fun deleteSubject(id: String): Int

    @Query("SELECT COUNT(*) FROM subject WHERE id IN (:ids)")
    suspend fun countSubjects(ids: Collection<String>): Int
}
