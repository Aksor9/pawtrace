package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.GatewayEntity

@Dao
internal interface GatewayDao {
    @Query("SELECT * FROM gateway ORDER BY displayName")
    fun observeAll(): Flow<List<GatewayEntity>>

    @Upsert
    suspend fun upsert(gateway: GatewayEntity)

    @Query("UPDATE gateway SET isDefault = (id = :id)")
    suspend fun setDefault(id: String)

    /** Only if there is no default. */
    @Query(
        """
        UPDATE gateway SET isDefault = 1
        WHERE id = (SELECT id FROM gateway ORDER BY displayName LIMIT 1)
            AND NOT EXISTS (SELECT 1 FROM gateway WHERE isDefault)
        """,
    )
    suspend fun chooseDefault()

    @Query("DELETE FROM gateway WHERE id = :id")
    suspend fun delete(id: String): Int
}
