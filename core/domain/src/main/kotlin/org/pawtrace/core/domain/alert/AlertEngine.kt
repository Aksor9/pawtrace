package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.Severity
import kotlin.time.Duration.Companion.seconds

/**
 * Evaluates the rules (SDD §13). It is a pure function: what it knows of the past are the [AlertRecord]s, and
 * whoever calls it stores and shows the changes.
 */
public object AlertEngine {
    /** @param records the last alert of each rule and animal that ever had one. */
    public fun evaluate(
        input: AlertInput,
        records: Map<AlertKey, AlertRecord>,
    ): AlertEvaluation {
        val phases = LinkedHashMap<AlertKey, AlertPhase>()
        val changes = ArrayList<AlertChange>()
        input.watches().forEach { (key, watch) ->
            val step = Lifecycle(input, watch.rule, records[key]).step(key, watch.reading)
            phases[key] = step.phase
            step.change?.let(changes::add)
        }
        // The rule was deleted or turned off, the outing ended, or the animal is not in it any more.
        records.filterKeys { it !in phases }.values.map { it.event }.filter { it.isActive }.mapTo(changes) {
            AlertChange.Resolved(it)
        }
        return AlertEvaluation(phases, changes)
    }

    private class Watch(
        val rule: AlertRule,
        val reading: Reading,
    )

    private fun AlertInput.watches(): Map<AlertKey, Watch> {
        val readers = animals.map { AnimalReader(it, this) }
        val inForce = rules.filter { it.common.enabled && (outing != null || !it.common.outingOnly) }
        return buildMap {
            inForce.forEach { rule ->
                if (rule is AlertRule.GatewayDisconnected) {
                    put(AlertKey(rule.common.id), Watch(rule, readGateway(rule)))
                } else {
                    readers.filter { rule.watches(it.animal, outing) }.forEach {
                        put(AlertKey(rule.common.id, it.animal.subject.id), Watch(rule, it.read(rule)))
                    }
                }
            }
        }
    }

    private fun AlertRule.watches(
        animal: WatchedAnimal,
        outing: Outing?,
    ): Boolean {
        val id = animal.subject.id
        val isInScope =
            when (val scope = common.scope) {
                AlertScope.Everyone -> true
                is AlertScope.Groups -> scope.ids.any { it in animal.groups }
                is AlertScope.Subjects -> id in scope.ids
            }
        // The one that stays at home is far away, and that is fine.
        val isThere = !common.outingOnly || outing == null || outing.subjects.isEmpty() || id in outing.subjects
        return isInScope && isThere
    }
}

/** The state machine of §13.2, for a rule and an animal. */
private class Lifecycle(
    private val input: AlertInput,
    private val rule: AlertRule,
    private val record: AlertRecord?,
) {
    class Step(
        val phase: AlertPhase,
        val change: AlertChange? = null,
    )

    fun step(
        key: AlertKey,
        reading: Reading,
    ): Step = if (record?.event?.isActive == true) stepActive(record, reading) else stepInactive(key, reading)

    private fun stepInactive(
        key: AlertKey,
        reading: Reading,
    ): Step =
        when (reading) {
            Reading.Unknown -> {
                Step(AlertPhase.PAUSED)
            }

            Reading.Clear, Reading.Between -> {
                Step(AlertPhase.INACTIVE)
            }

            Reading.Unconfirmed -> {
                Step(AlertPhase.PENDING)
            }

            is Reading.Met -> {
                if (isTooSoonFor(reading.severity)) {
                    Step(AlertPhase.COOLDOWN)
                } else {
                    Step(AlertPhase.ACTIVE, AlertChange.Raised(key, reading.severity, reading.details))
                }
            }
        }

    /** The cooldown is for what comes and goes. Something worse than the last time can not wait. */
    private fun isTooSoonFor(severity: Severity): Boolean {
        val last = record?.event ?: return false
        val cooldown = rule.common.cooldown ?: input.settings[Defaults.ALERT_COOLDOWN_SEC].seconds
        return last.resolvedAt?.let { input.now < it + cooldown } == true && severity <= last.severity
    }

    private fun stepActive(
        record: AlertRecord,
        reading: Reading,
    ): Step {
        val event = record.event
        val phase = if (event.acknowledgedAt == null) AlertPhase.ACTIVE else AlertPhase.ACKNOWLEDGED
        return when {
            reading == Reading.Clear -> {
                Step(AlertPhase.INACTIVE, AlertChange.Resolved(event))
            }

            reading is Reading.Met && reading.severity > event.severity -> {
                Step(AlertPhase.ACTIVE, AlertChange.Escalated(event, reading.severity, reading.details))
            }

            record.needsRepetition() -> {
                // With the distance of now, and not that of the first time.
                val details = (reading as? Reading.Met)?.details ?: event.details
                Step(phase, AlertChange.Repeated(event.copy(details = details)))
            }

            else -> {
                Step(phase)
            }
        }
    }

    private fun AlertRecord.needsRepetition(): Boolean {
        val pause = event.snoozedUntil
        return when {
            event.acknowledgedAt != null -> false

            pause != null && input.now < pause -> false

            // The end of the pause, whatever the severity.
            pause != null && (shownAt == null || shownAt < pause) -> true

            else -> event.severity == Severity.CRITICAL && isTimeToRepeat()
        }
    }

    private fun AlertRecord.isTimeToRepeat(): Boolean {
        val wait = input.settings[Defaults.ALERT_CRITICAL_REPEAT_SEC].seconds
        return shownAt == null || input.now >= shownAt + wait
    }
}
