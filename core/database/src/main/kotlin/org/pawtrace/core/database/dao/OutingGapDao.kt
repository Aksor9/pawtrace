package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.OutingGapEntity
import kotlin.time.Instant

@Dao
internal interface OutingGapDao {
    @Query("SELECT * FROM outing_gap WHERE outingId = :id ORDER BY startedAt")
    fun observeAll(id: String): Flow<List<OutingGapEntity>>

    @Query("SELECT EXISTS (SELECT 1 FROM outing_gap WHERE outingId = :id AND endedAt IS NULL)")
    suspend fun hasOpen(id: String): Boolean

    @Insert
    suspend fun insert(gap: OutingGapEntity)

    @Query("UPDATE outing_gap SET endedAt = MAX(startedAt, :at) WHERE outingId = :id AND endedAt IS NULL")
    suspend fun close(
        id: String,
        at: Instant,
    )
}
