package org.pawtrace.core.domain.alert

import org.pawtrace.core.domain.freshness.Pace
import org.pawtrace.core.domain.settings.AppSettings
import org.pawtrace.core.domain.settings.EffectiveSubjectSettings
import org.pawtrace.core.domain.tracking.UserPlace
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.PositionFix
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Evaluates the rules one step after another and remembers the alerts, as the app does. */
internal class AlertBench(
    vararg rules: AlertRule,
) {
    val clock = FakeClock(Samples.START)
    val luna = Samples.subject("Luna")

    var rules: List<AlertRule> = rules.toList()
    var settings = AppSettings.DEFAULT
    var link: GatewayLink = GatewayLink.Listening(Samples.START)
    var user: UserPlace? = place(Samples.PLACE)
    var outing: Outing? = null
    var places = AlertPlaces()
    var animals = listOf(watched(luna))

    /** The last alert of each rule and animal. */
    val records = mutableMapOf<AlertKey, AlertRecord>()

    /** All that happened, in order. */
    val changes = mutableListOf<AlertChange>()

    private var lastId = 0

    fun place(
        position: LatLonE7,
        source: UserPlaceSource = UserPlaceSource.PHONE,
    ) = UserPlace(UserLocation(position, clock.now()), source, Duration.ZERO)

    fun watched(
        subject: Subject,
        pace: Pace = Pace(1.minutes, isKnown = true),
    ) = WatchedAnimal(subject, EffectiveSubjectSettings(subject.overrides, Samples.DOG, settings), pace)

    fun edit(change: (WatchedAnimal) -> WatchedAnimal) {
        animals = animals.map(change)
    }

    /** Luna says where she is now, and the rules look at it. */
    fun hearAt(
        distanceM: Number,
        change: (PositionFix) -> PositionFix = { it },
    ): AlertPhase = hearAt(Geodesy.destination(Samples.PLACE, bearingDeg = 90.0, distanceM.toDouble()), change)

    fun hearAt(
        position: LatLonE7,
        change: (PositionFix) -> PositionFix = { it },
    ): AlertPhase {
        val now = clock.now()
        val fix = PositionFix(Samples.NODE, position, now, now, PositionSource.RADIO, subjectId = luna.id)
        edit { it.copy(fixes = listOf(change(fix)) + it.fixes) }
        return look()
    }

    /** One position per minute. */
    fun walk(vararg distancesM: Int): List<AlertPhase> =
        distancesM.map {
            clock.advanceBy(1.minutes)
            hearAt(it)
        }

    fun wait(duration: Duration): AlertPhase {
        clock.advanceBy(duration)
        return look()
    }

    /** @return the phase of the first rule with the first animal. */
    fun look(): AlertPhase {
        val input =
            AlertInput(
                clock.now(),
                rules,
                animals,
                settings,
                link,
                outing?.startedAt ?: Samples.START,
                user,
                outing,
                places,
            )
        val evaluation = AlertEngine.evaluate(input, records)
        evaluation.changes.forEach(::remember)
        changes += evaluation.changes
        return evaluation.phases.values.firstOrNull() ?: AlertPhase.INACTIVE
    }

    fun snooze(duration: Duration) {
        records.replaceAll { _, record ->
            record.copy(event = record.event.copy(snoozedUntil = clock.now() + duration))
        }
    }

    fun acknowledge() {
        records.replaceAll { _, record ->
            record.copy(event = record.event.copy(acknowledgedAt = record.event.acknowledgedAt ?: clock.now()))
        }
    }

    private fun remember(change: AlertChange) {
        val now = clock.now()
        val record =
            when (change) {
                is AlertChange.Raised -> {
                    val id = AlertEventId("${++lastId}")
                    val (rule, subject) = change.key
                    AlertRecord(
                        AlertEvent(id, rule, change.severity, now, subject, details = change.details),
                        shownAt = now,
                    )
                }

                is AlertChange.Escalated -> {
                    val worse =
                        change.event.copy(
                            severity = change.severity,
                            acknowledgedAt = null,
                            snoozedUntil = null,
                        )
                    AlertRecord(worse.copy(details = change.details), shownAt = now)
                }

                is AlertChange.Repeated -> {
                    AlertRecord(change.event, shownAt = now)
                }

                is AlertChange.Resolved -> {
                    AlertRecord(change.event.copy(resolvedAt = now))
                }
            }
        records[record.event.key] = record
    }

    companion object {
        fun common(
            id: String = "rule",
            severity: Severity = Severity.WARNING,
        ) = RuleCommon(RuleId(id), severity)
    }
}
