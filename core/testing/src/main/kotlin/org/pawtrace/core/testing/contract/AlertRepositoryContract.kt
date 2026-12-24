package org.pawtrace.core.testing.contract

import kotlinx.coroutines.flow.first
import org.pawtrace.core.domain.repository.AlertRepository
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.DistanceOrigin
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.LeashReference
import org.pawtrace.core.model.MarkerId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private fun common(id: String) = RuleCommon(RuleId(id), Severity.WARNING)

private val everyRule: List<AlertRule> =
    listOf(
        AlertRule.LeashDistance(common("leash"), maxDistanceM = 400, LeashReference.Marker(MarkerId("car"))),
        AlertRule.LeashDistance(common("own leash"), fallback = MarkerId("car")),
        AlertRule.StalePosition(
            RuleCommon(
                RuleId("stale"),
                Severity.CRITICAL,
                AlertScope.Subjects(setOf(SubjectId("nala"))),
                enabled = false,
                outingOnly = true,
                cooldown = 5.minutes,
            ),
        ),
        AlertRule.LowBattery(common("battery").copy(scope = AlertScope.Groups(setOf(GroupId("pack")))), 25),
        AlertRule.GatewayDisconnected(common("gateway"), after = 90.seconds),
        AlertRule.GeofenceCrossing(common("fence"), GeofenceId("farm"), GeofenceTrigger.EXIT),
        AlertRule.Speed(common("speed"), thresholdKmh = 15, sustainedFor = 60.seconds),
        AlertRule.Immobile(common("immobile"), radiusM = 20, duration = 10.minutes, minDistanceFromUserM = 100),
    )

private val first = AlertEvent(AlertEventId("1"), RuleId("leash"), Severity.WARNING, Samples.START, SubjectId("nala"))
private val second = AlertEvent(AlertEventId("2"), RuleId("gateway"), Severity.CRITICAL, Samples.START + 1.minutes)
private val everyDetails: List<AlertDetails> =
    listOf(
        AlertDetails.Distance(distanceM = 340, limitM = 300, DistanceOrigin.GATEWAY, isTimeApproximate = true),
        AlertDetails.Silence(Samples.START - 12.minutes),
        AlertDetails.BatteryLevel(18),
        AlertDetails.Crossing("Farm", GeofenceTrigger.ENTER, isTimeApproximate = true),
        AlertDetails.Pace(21),
        AlertDetails.Stillness(Samples.START - 20.minutes, distanceM = 640, isTimeApproximate = true),
        AlertDetails.Stillness(Samples.START - 20.minutes),
    )
private val later = Samples.START + 5.minutes

/** An implementation whose storage needs the subjects to exist must create `nala` first. */
public val AlertRepositoryContract: PortContract<AlertRepository> =
    PortContract {
        case("every type of rule is stored with its parameters") { repository ->
            everyRule.forEach { repository.saveRule(it).assertOk() }
            assertEquals(everyRule.toSet(), repository.rules.first().toSet())
        }
        case("rules can be replaced and deleted, and their alerts stay") { repository ->
            repository.saveRule(everyRule.first()).assertOk()
            val changed = AlertRule.LeashDistance(common("leash"))
            repository.saveRule(changed).assertOk()
            assertEquals(listOf<AlertRule>(changed), repository.rules.first())
            repository.record(first).assertOk()
            repository.deleteRule(RuleId("leash")).assertOk()
            assertEquals(emptyList(), repository.rules.first())
            assertEquals(listOf(first), repository.events.first())
            repository.deleteRule(RuleId("leash")).assertNotFound()
        }
        case("an alert stays active until it is resolved") { repository ->
            everyRule.forEach { repository.saveRule(it).assertOk() }
            repository.record(first).assertOk()
            repository.record(second).assertOk()
            assertEquals(listOf(second, first), repository.active.first())
            repository.acknowledge(first.id, later).assertOk()
            assertEquals(listOf(second, first.copy(acknowledgedAt = later)), repository.active.first())
            repository.resolve(first.id, later).assertOk()
            assertEquals(listOf(second), repository.active.first())
            val resolved = first.copy(acknowledgedAt = later, resolvedAt = later)
            assertEquals(listOf(second, resolved), repository.events.first())
        }
        case("an alert keeps what was measured, and can be recorded again when it gets worse") { repository ->
            everyRule.forEach { repository.saveRule(it).assertOk() }
            everyDetails.forEach { details ->
                repository.record(first.copy(details = details)).assertOk()
                assertEquals(
                    details,
                    repository.events
                        .first()
                        .single()
                        .details,
                )
            }
            val worse = first.copy(severity = Severity.CRITICAL, details = everyDetails.first())
            repository.acknowledge(first.id, later).assertOk()
            repository.record(worse).assertOk()
            assertEquals(listOf(worse), repository.active.first())
        }
        case("the last time to be told again is kept") { repository ->
            everyRule.forEach { repository.saveRule(it).assertOk() }
            repository.record(first).assertOk()
            repository.snooze(first.id, later).assertOk()
            repository.snooze(first.id, later + 1.minutes).assertOk()
            assertEquals(first.copy(snoozedUntil = later + 1.minutes), repository.active.first().single())
        }
        case("the first acknowledgement and resolution are kept") { repository ->
            everyRule.forEach { repository.saveRule(it).assertOk() }
            repository.record(first).assertOk()
            listOf(later, later + 1.minutes).forEach {
                repository.acknowledge(first.id, it).assertOk()
                repository.resolve(first.id, it).assertOk()
            }
            assertEquals(first.copy(acknowledgedAt = later, resolvedAt = later), repository.events.first().single())
        }
        case("an unknown alert can not be answered or resolved") { repository ->
            repository.acknowledge(first.id, later).assertNotFound()
            repository.snooze(first.id, later).assertNotFound()
            repository.resolve(first.id, later).assertNotFound()
        }
    }
