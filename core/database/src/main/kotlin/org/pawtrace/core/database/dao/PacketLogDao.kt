package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.PacketLogEntity
import org.pawtrace.core.domain.diagnostics.PacketDirection
import org.pawtrace.core.domain.diagnostics.PacketKind

@Dao
internal interface PacketLogDao {
    /** @return its id. They are given in order. */
    @Insert
    suspend fun insert(packet: PacketLogEntity): Long

    @Query("DELETE FROM packet_log WHERE id <= :id")
    suspend fun deleteUntil(id: Long)

    @Query(
        "SELECT * FROM packet_log WHERE (:direction IS NULL OR direction = :direction) " +
            "AND (:kind IS NULL OR kind = :kind) " +
            "AND (:node IS NULL OR source = :node OR destination = :node) ORDER BY id DESC LIMIT :limit",
    )
    fun observeLatest(
        direction: PacketDirection?,
        kind: PacketKind?,
        node: Long?,
        limit: Int,
    ): Flow<List<PacketLogEntity>>
}
