package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.TelemetryEntity
import kotlin.time.Instant

@Dao
internal interface TelemetryDao {
    @Insert
    suspend fun insert(telemetry: TelemetryEntity)

    @Query("SELECT * FROM telemetry WHERE nodeNum = :nodeNum AND rxTime >= :since ORDER BY rxTime, id")
    fun observeHistory(
        nodeNum: Long,
        since: Instant,
    ): Flow<List<TelemetryEntity>>

    @Query(
        "SELECT t.* FROM node n INNER JOIN telemetry t ON t.id = " +
            "(SELECT id FROM telemetry WHERE nodeNum = n.nodeNum ORDER BY rxTime DESC, id DESC LIMIT 1)",
    )
    fun observeLatest(): Flow<List<TelemetryEntity>>
}
