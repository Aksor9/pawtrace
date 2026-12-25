package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.CommandEntity
import org.pawtrace.core.domain.command.CommandType
import kotlin.time.Instant

@Dao
internal interface CommandDao {
    @Query("SELECT * FROM command_log WHERE finishedAt IS NULL ORDER BY queuedAt")
    fun observeUnfinished(): Flow<List<CommandEntity>>

    @Query(
        """
        SELECT * FROM command_log WHERE nodeNum = :node AND queuedAt = (
            SELECT MAX(queuedAt) FROM command_log AS other
            WHERE other.nodeNum = command_log.nodeNum AND other.type = command_log.type
        )
        """,
    )
    fun observeLatest(node: Long): Flow<List<CommandEntity>>

    @Query("SELECT MAX(finishedAt) FROM command_log WHERE nodeNum = :node AND type = :type AND status = 'ANSWERED'")
    fun observeLastAnswer(
        node: Long,
        type: CommandType,
    ): Flow<Instant?>

    @Upsert
    suspend fun upsert(command: CommandEntity)

    @Query("SELECT * FROM command_log WHERE id = :id")
    suspend fun find(id: String): CommandEntity?

    @Query("SELECT * FROM command_log WHERE sentAt IS NOT NULL ORDER BY sentAt DESC LIMIT :limit")
    suspend fun lastSent(limit: Int): List<CommandEntity>
}
