package org.pawtrace.core.testing.fake

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.RuleId
import kotlin.time.Instant

public class InMemoryAlertRepository : AlertRepository {
    private val rulesById = MutableStateFlow(emptyMap<RuleId, AlertRule>())
    private val eventsById = MutableStateFlow(emptyMap<AlertEventId, AlertEvent>())

    override val rules: Flow<List<AlertRule>> = rulesById.map { it.values.toList() }

    override val events: Flow<List<AlertEvent>> =
        eventsById.map { all -> all.values.sortedByDescending { it.triggeredAt } }

    override val active: Flow<List<AlertEvent>> = events.map { all -> all.filter { it.isActive } }

    override suspend fun saveRule(rule: AlertRule): AppResult<Unit> = rulesById.put(rule.common.id, rule)

    override suspend fun deleteRule(id: RuleId): AppResult<Unit> = rulesById.delete(id, "rule")

    override suspend fun record(event: AlertEvent): AppResult<Unit> = eventsById.put(event.id, event)

    override suspend fun acknowledge(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit> = eventsById.edit(id, "alert") { it.copy(acknowledgedAt = it.acknowledgedAt ?: at) }

    override suspend fun snooze(
        id: AlertEventId,
        until: Instant,
    ): AppResult<Unit> = eventsById.edit(id, "alert") { it.copy(snoozedUntil = until) }

    override suspend fun resolve(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit> = eventsById.edit(id, "alert") { it.copy(resolvedAt = it.resolvedAt ?: at) }
}
