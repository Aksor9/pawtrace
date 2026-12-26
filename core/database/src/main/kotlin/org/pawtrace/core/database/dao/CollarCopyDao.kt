package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.CollarCopyEntity

@Dao
internal interface CollarCopyDao {
    @Query("SELECT * FROM collar_copy ORDER BY savedAt DESC, nodeNum")
    fun observeAll(): Flow<List<CollarCopyEntity>>

    @Query("SELECT * FROM collar_copy WHERE nodeNum = :nodeNum")
    suspend fun find(nodeNum: Long): CollarCopyEntity?

    @Upsert
    suspend fun upsert(copy: CollarCopyEntity)
}
