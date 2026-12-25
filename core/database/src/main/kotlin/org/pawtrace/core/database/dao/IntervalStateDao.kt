package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.IntervalStateEntity

@Dao
internal interface IntervalStateDao {
    @Query("SELECT * FROM tracker_interval_state ORDER BY nodeNum")
    fun observeAll(): Flow<List<IntervalStateEntity>>

    @Query("SELECT * FROM tracker_interval_state WHERE nodeNum = :node")
    suspend fun find(node: Long): IntervalStateEntity?

    @Upsert
    suspend fun upsert(state: IntervalStateEntity)

    @Query("DELETE FROM tracker_interval_state WHERE nodeNum = :node")
    suspend fun delete(node: Long)
}
