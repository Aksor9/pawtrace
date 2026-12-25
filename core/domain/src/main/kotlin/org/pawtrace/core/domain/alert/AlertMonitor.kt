package org.pawtrace.core.domain.alert

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.device.AlertNotification
import org.pawtrace.core.domain.device.Notifier
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.SubjectId
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Watches the animals: evaluates the rules, stores what they say and tells the user (SDD §13.3). */
public class AlertMonitor(
    private val inputs: AlertInputs,
    private val alerts: AlertRepository,
    private val notifier: Notifier,
    private val logger: Logger,
) {
    /** Until it is cancelled. Only one can run at a time, or the user would be told twice. */
    public suspend fun run() {
        val watch = Watch(alerts.events.first())
        // An answer removes the notification at once, wherever the user does it.
        combine(inputs.of(alerts.rules), alerts.active) { input, _ -> input }.collect(watch::evaluate)
    }

    private inner class Watch(
        history: List<AlertEvent>,
    ) {
        /** They are here too, so that an alert that could not be stored is not raised again and again. */
        private val records: MutableMap<AlertKey, AlertRecord> =
            history
                .sortedBy { it.triggeredAt }
                .associate { it.key to AlertRecord(it) }
                .toMutableMap()

        suspend fun evaluate(input: AlertInput) {
            readAnswers()
            AlertEngine.evaluate(input, records).changes.forEach { apply(it, input) }
        }

        private suspend fun readAnswers() {
            // Read now, because an older list could acknowledge an alert that is worse since then.
            val stored = alerts.active.first().associateBy { it.id }
            records.filterValues { it.event.acknowledgedAt == null }.forEach { (key, record) ->
                val answer = stored[record.event.id] ?: return@forEach
                val event =
                    record.event.copy(acknowledgedAt = answer.acknowledgedAt, snoozedUntil = answer.snoozedUntil)
                if (event != record.event) {
                    records[key] = record.copy(event = event)
                    notifier.cancel(event.id)
                }
            }
        }

        private suspend fun apply(
            change: AlertChange,
            input: AlertInput,
        ) {
            when (change) {
                is AlertChange.Raised -> {
                    tell(change.toEvent(input), input)
                }

                is AlertChange.Escalated -> {
                    val event =
                        change.event.copy(
                            severity = change.severity,
                            acknowledgedAt = null,
                            snoozedUntil = null,
                            details = change.details,
                        )
                    tell(event, input)
                }

                is AlertChange.Repeated -> {
                    show(change.event, input)
                }

                is AlertChange.Resolved -> {
                    resolve(change.event, input.now)
                }
            }
        }

        private suspend fun tell(
            event: AlertEvent,
            input: AlertInput,
        ) {
            alerts.record(event).logFailure("store")
            show(event, input)
        }

        private suspend fun show(
            event: AlertEvent,
            input: AlertInput,
        ) {
            records[event.key] = AlertRecord(event, shownAt = input.now)
            notifier.show(AlertNotification(event, input.nameOf(event.subjectId))).logFailure("show")
        }

        private suspend fun resolve(
            event: AlertEvent,
            now: Instant,
        ) {
            // The clock of the phone can go back.
            val resolvedAt = maxOf(now, event.triggeredAt)
            records[event.key] = AlertRecord(event.copy(resolvedAt = resolvedAt))
            alerts.resolve(event.id, resolvedAt).logFailure("resolve")
            notifier.cancel(event.id)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun AlertChange.Raised.toEvent(input: AlertInput) =
        AlertEvent(
            id = AlertEventId(Uuid.random().toString()),
            ruleId = key.rule,
            severity = severity,
            triggeredAt = input.now,
            subjectId = key.subject,
            outingId = input.outing?.id,
            details = details,
        )

    private fun AlertInput.nameOf(id: SubjectId?): String? = animals.find { it.subject.id == id }?.subject?.name

    private fun AppResult<Unit>.logFailure(action: String) {
        if (this is AppResult.Err) logger.log(LogLevel.WARN, "alerts", "Could not $action an alert: ${error.code}")
    }
}
