package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.database.entity.AlertEventEntity
import org.pawtrace.core.database.entity.AlertRuleEntity
import kotlin.time.Instant

@Dao
internal interface AlertDao {
    @Query("SELECT * FROM alert_rule ORDER BY id")
    fun observeRules(): Flow<List<AlertRuleEntity>>

    @Upsert
    suspend fun upsert(rule: AlertRuleEntity)

    @Query("DELETE FROM alert_rule WHERE id = :id")
    suspend fun deleteRule(id: String): Int

    @Query("SELECT * FROM alert_event ORDER BY triggeredAt DESC")
    fun observeEvents(): Flow<List<AlertEventEntity>>

    @Query("SELECT * FROM alert_event WHERE resolvedAt IS NULL ORDER BY triggeredAt DESC")
    fun observeActive(): Flow<List<AlertEventEntity>>

    @Upsert
    suspend fun upsert(event: AlertEventEntity)

    /** Keeps the first acknowledgement. */
    @Query("UPDATE alert_event SET acknowledgedAt = COALESCE(acknowledgedAt, :at) WHERE id = :id")
    suspend fun acknowledge(
        id: String,
        at: Instant,
    ): Int

    @Query("UPDATE alert_event SET snoozedUntil = :until WHERE id = :id")
    suspend fun snooze(
        id: String,
        until: Instant,
    ): Int

    /** Keeps the first resolution. */
    @Query("UPDATE alert_event SET resolvedAt = COALESCE(resolvedAt, :at) WHERE id = :id")
    suspend fun resolve(
        id: String,
        at: Instant,
    ): Int
}
