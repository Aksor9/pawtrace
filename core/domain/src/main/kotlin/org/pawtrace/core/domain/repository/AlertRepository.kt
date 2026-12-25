package org.pawtrace.core.domain.repository

import kotlinx.coroutines.flow.Flow
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.RuleId
import kotlin.time.Instant

/** Alert rules and what they triggered. */
public interface AlertRepository {
    public val rules: Flow<List<AlertRule>>

    /** Alerts that are not resolved, newest first. */
    public val active: Flow<List<AlertEvent>>

    /** All the alerts, newest first. */
    public val events: Flow<List<AlertEvent>>

    /** Creates the rule or replaces the one with the same identifier. */
    public suspend fun saveRule(rule: AlertRule): AppResult<Unit>

    /** The alerts that the rule triggered stay in the history. */
    public suspend fun deleteRule(id: RuleId): AppResult<Unit>

    public suspend fun record(event: AlertEvent): AppResult<Unit>

    /** Keeps the first time if it was acknowledged before. Fails with [AppError.NotFound]. */
    public suspend fun acknowledge(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit>

    /** It says nothing until that time. The last one counts. Fails with [AppError.NotFound]. */
    public suspend fun snooze(
        id: AlertEventId,
        until: Instant,
    ): AppResult<Unit>

    /** Keeps the first time if it was resolved before. Fails with [AppError.NotFound]. */
    public suspend fun resolve(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit>
}
