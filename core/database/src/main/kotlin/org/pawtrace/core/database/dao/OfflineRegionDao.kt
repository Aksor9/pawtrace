package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.OfflineRegionEntity

@Dao
internal interface OfflineRegionDao {
    @Query("SELECT * FROM offline_region ORDER BY name")
    fun observeAll(): Flow<List<OfflineRegionEntity>>

    @Query("SELECT * FROM offline_region WHERE id = :id")
    suspend fun find(id: String): OfflineRegionEntity?

    @Upsert
    suspend fun upsert(region: OfflineRegionEntity)

    @Query("DELETE FROM offline_region WHERE id = :id")
    suspend fun delete(id: String): Int
}
