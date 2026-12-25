package org.pawtrace.core.database.dao

import androidx.room3.Dao
import androidx.room3.Query
import kotlin.time.Instant

/** Each one deletes at most `limit` rows and says how many. */
@Dao
internal interface RetentionDao {
    @Query(
        """
        DELETE FROM position_fix WHERE id IN (
            SELECT id FROM position_fix
            WHERE outingId IS NULL AND fixTime < :before AND id NOT IN (
                SELECT p.id FROM subject s INNER JOIN position_fix p ON p.id =
                    (SELECT id FROM position_fix WHERE subjectId = s.id ORDER BY fixTime DESC, id DESC LIMIT 1)
            )
            LIMIT :limit
        )
        """,
    )
    suspend fun deletePositions(
        before: Instant,
        limit: Int,
    ): Int

    @Query("DELETE FROM telemetry WHERE id IN (SELECT id FROM telemetry WHERE rxTime < :before LIMIT :limit)")
    suspend fun deleteTelemetry(
        before: Instant,
        limit: Int,
    ): Int

    @Query("DELETE FROM command_log WHERE id IN (SELECT id FROM command_log WHERE finishedAt < :before LIMIT :limit)")
    suspend fun deleteCommands(
        before: Instant,
        limit: Int,
    ): Int

    @Query(
        "DELETE FROM alert_event WHERE id IN " +
            "(SELECT id FROM alert_event WHERE outingId IS NULL AND resolvedAt < :before LIMIT :limit)",
    )
    suspend fun deleteAlerts(
        before: Instant,
        limit: Int,
    ): Int
}
