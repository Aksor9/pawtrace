package org.pawtrace.core.database.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.database.PawTraceDatabase
import org.pawtrace.core.database.entity.toEntity
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.RuleId
import kotlin.time.Instant

internal class RoomAlertRepository(
    private val database: PawTraceDatabase,
) : AlertRepository {
    private val dao = database.alerts()

    override val rules: Flow<List<AlertRule>> =
        dao.observeRules().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override val active: Flow<List<AlertEvent>> =
        dao.observeActive().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override val events: Flow<List<AlertEvent>> =
        dao.observeEvents().distinctUntilChanged().map { rows -> rows.map { it.toModel() } }

    override suspend fun saveRule(rule: AlertRule): AppResult<Unit> =
        database.write("save rule") {
            dao.upsert(rule.toEntity())
            DONE
        }

    override suspend fun deleteRule(id: RuleId): AppResult<Unit> =
        database.write("delete rule") { dao.deleteRule(id.value).orNotFound("rule") }

    override suspend fun record(event: AlertEvent): AppResult<Unit> =
        database.write("store alert") {
            dao.upsert(event.toEntity())
            DONE
        }

    override suspend fun acknowledge(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit> = database.write("acknowledge alert") { dao.acknowledge(id.value, at).orNotFound("alert") }

    override suspend fun snooze(
        id: AlertEventId,
        until: Instant,
    ): AppResult<Unit> = database.write("snooze alert") { dao.snooze(id.value, until).orNotFound("alert") }

    override suspend fun resolve(
        id: AlertEventId,
        at: Instant,
    ): AppResult<Unit> = database.write("resolve alert") { dao.resolve(id.value, at).orNotFound("alert") }
}
