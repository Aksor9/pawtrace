package org.pawtrace.core.domain.alert

import org.junit.jupiter.api.Test
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.alert.AlertBench.Companion.common
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.AlertScope
import org.pawtrace.core.model.GroupId
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The state machine of SDD §13.2, with a virtual leash of 300 m that is critical beyond 450 m. */
class AlertLifecycleTest {
    private val leash = AlertRule.LeashDistance(common("leash"))
    private val bench = AlertBench(leash)

    private fun severities() =
        bench.changes.mapNotNull {
            when (it) {
                is AlertChange.Raised -> it.severity
                is AlertChange.Escalated -> it.severity
                else -> null
            }
        }

    @Test
    fun `an alert is pending until a second position confirms it`() {
        assertEquals(
            listOf(AlertPhase.INACTIVE, AlertPhase.PENDING, AlertPhase.ACTIVE, AlertPhase.ACTIVE),
            bench.walk(100, 320, 330, 340),
        )
        assertEquals(1, bench.changes.size)
    }

    @Test
    fun `a single wrong position does not trigger anything`() {
        assertEquals(
            listOf(AlertPhase.INACTIVE, AlertPhase.PENDING, AlertPhase.INACTIVE, AlertPhase.INACTIVE),
            bench.walk(100, 900, 100, 100),
        )
        assertTrue(bench.changes.isEmpty())
    }

    @Test
    fun `the number of positions to confirm is a setting`() {
        bench.settings = checkNotNull(bench.settings.with(Defaults.ALERT_CONFIRM_FIXES, 1).getOrNull())
        assertEquals(listOf(AlertPhase.ACTIVE), bench.walk(320))
    }

    @Test
    fun `an animal that goes around the limit gives a single alert`() {
        bench.walk(100, 310, 320)
        repeat(20) { bench.walk(290, 310, 295, 280, 305) }
        assertIs<AlertChange.Raised>(bench.changes.single())
    }

    @Test
    fun `it ends when two positions are below the hysteresis`() {
        bench.walk(310, 320)
        // 271 m is below the limit, but not enough.
        assertEquals(listOf(AlertPhase.ACTIVE, AlertPhase.ACTIVE), bench.walk(271, 271))
        assertEquals(listOf(AlertPhase.ACTIVE, AlertPhase.INACTIVE), bench.walk(260, 260))
        assertIs<AlertChange.Resolved>(bench.changes.last())
    }

    @Test
    fun `it does not start again until the cooldown ends`() {
        bench.walk(310, 320, 100, 100)
        assertEquals(listOf(AlertPhase.PENDING, AlertPhase.COOLDOWN, AlertPhase.COOLDOWN), bench.walk(310, 320, 320))
        assertEquals(AlertPhase.COOLDOWN, bench.wait(1.minutes))
        assertEquals(AlertPhase.ACTIVE, bench.wait(1.minutes))
        assertEquals(2, bench.changes.count { it is AlertChange.Raised })
    }

    @Test
    fun `each rule can have its own cooldown`() {
        bench.rules = listOf(leash.copy(common = leash.common.copy(cooldown = Duration.ZERO)))
        assertEquals(AlertPhase.ACTIVE, bench.walk(310, 320, 100, 100, 310, 320).last())
    }

    @Test
    fun `the cooldown does not silence what is worse than the last time`() {
        bench.walk(310, 320, 100, 100)
        assertEquals(AlertPhase.ACTIVE, bench.walk(500, 520).last())
        assertEquals(listOf(Severity.WARNING, Severity.CRITICAL), severities())
    }

    @Test
    fun `it gets worse without being another alert, and does not get better until it ends`() {
        bench.walk(310, 320, 500, 520)
        val worse = assertIs<AlertChange.Escalated>(bench.changes.last())
        assertEquals(Severity.CRITICAL, worse.severity)
        bench.walk(310, 310)
        val record = bench.records.values.single()
        assertEquals(Severity.CRITICAL, record.event.severity)
        assertEquals("1", record.event.id.value)
        assertTrue(record.event.isActive)
    }

    @Test
    fun `it asks for the user again if it gets worse after the acknowledgement`() {
        bench.walk(310, 320)
        bench.acknowledge()
        assertEquals(AlertPhase.ACKNOWLEDGED, bench.walk(330).last())
        assertEquals(AlertPhase.ACTIVE, bench.walk(500, 520).last())
        assertNull(
            bench.records.values
                .single()
                .event.acknowledgedAt,
        )
    }

    @Test
    fun `an acknowledged alert ends too`() {
        bench.walk(310, 320)
        bench.acknowledge()
        assertEquals(AlertPhase.INACTIVE, bench.walk(100, 100).last())
        assertIs<AlertChange.Resolved>(bench.changes.last())
    }

    @Test
    fun `a critical one repeats every minute until someone answers`() {
        bench.walk(500, 520)

        fun repetitions() = bench.changes.count { it is AlertChange.Repeated }
        bench.wait(59.seconds)
        assertEquals(0, repetitions())
        bench.wait(1.seconds)
        assertEquals(1, repetitions())
        bench.wait(30.seconds)
        assertEquals(1, repetitions())
        bench.wait(30.seconds)
        assertEquals(2, repetitions())
        bench.acknowledge()
        bench.wait(1.minutes)
        assertEquals(2, repetitions())
    }

    @Test
    fun `a snoozed alert is said again at its time, and a critical one repeats from then on`() {
        fun repetitions() = bench.changes.count { it is AlertChange.Repeated }
        bench.walk(310, 320)
        bench.snooze(10.minutes)
        bench.user = null
        bench.wait(9.minutes)
        assertEquals(0, repetitions())
        repeat(5) { bench.wait(1.minutes) }
        assertEquals(1, repetitions())

        bench.user = bench.place(Samples.PLACE)
        bench.walk(500, 520)
        assertEquals(listOf(Severity.WARNING, Severity.CRITICAL), severities())
        bench.snooze(10.minutes)
        repeat(9) { bench.wait(1.minutes) }
        assertEquals(1, repetitions())
        repeat(3) { bench.wait(1.minutes) }
        assertEquals(4, repetitions())
    }

    @Test
    fun `what gets worse does not wait for the end of the pause`() {
        bench.walk(310, 320)
        bench.snooze(30.minutes)
        bench.walk(500, 520)
        assertEquals(listOf(Severity.WARNING, Severity.CRITICAL), severities())
    }

    @Test
    fun `each repetition says the distance of now`() {
        bench.walk(500, 520, 700)
        val repeated = assertIs<AlertChange.Repeated>(bench.changes.last())
        assertEquals(700, (repeated.event.details as AlertDetails.Distance).distanceM)
    }

    @Test
    fun `a warning is said only once`() {
        bench.walk(310, 320)
        repeat(4) { bench.wait(1.minutes) }
        assertEquals(1, bench.changes.size)
    }

    @Test
    fun `after a restart, a critical one is said again and is not another one`() {
        bench.walk(500, 520)
        bench.records.replaceAll { _, record -> record.copy(shownAt = null) }
        bench.look()
        assertIs<AlertChange.Repeated>(bench.changes.last())
    }

    @Test
    fun `nothing changes while nobody can tell`() {
        bench.walk(310, 320)
        bench.user = null
        assertEquals(AlertPhase.ACTIVE, bench.walk(100, 100).last())
        bench.records.clear()
        assertEquals(AlertPhase.PAUSED, bench.look())
    }

    @Test
    fun `it ends if its rule is turned off or deleted, or if the animal is not there any more`() {
        val steps =
            listOf<AlertBench.() -> Unit>(
                { rules = listOf(leash.copy(common = leash.common.copy(enabled = false))) },
                { rules = emptyList() },
                { animals = emptyList() },
            )
        steps.forEach { step ->
            val bench = AlertBench(leash)
            bench.walk(310, 320)
            bench.step()
            bench.look()
            assertIs<AlertChange.Resolved>(bench.changes.last())
        }
    }

    @Test
    fun `a rule looks at its animals only`() {
        val nala = Samples.subject("Nala")
        val pack = GroupId("pack")

        fun phases(scope: AlertScope): Set<String?> {
            val bench = AlertBench(leash.copy(common = leash.common.copy(scope = scope)))
            bench.animals = listOf(bench.watched(bench.luna).copy(groups = setOf(pack)), bench.watched(nala))
            bench.walk(310, 320)
            return bench.records.keys
                .map { it.subject?.value }
                .toSet()
        }
        // The bench gives the same positions to both.
        assertEquals(setOf("Luna", "Nala"), phases(AlertScope.Everyone))
        assertEquals(setOf("Luna"), phases(AlertScope.Groups(setOf(pack, GroupId("other")))))
        assertEquals(setOf("Nala"), phases(AlertScope.Subjects(setOf(nala.id))))
    }

    @Test
    fun `a rule for outings starts and ends with them, and only for the animals that go`() {
        bench.rules = listOf(leash.copy(common = leash.common.copy(outingOnly = true)))
        bench.walk(310, 320)
        assertTrue(bench.changes.isEmpty())
        val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(Samples.subject("Nala").id))
        bench.outing = outing
        bench.look()
        assertTrue(bench.changes.isEmpty())
        bench.outing = outing.copy(subjects = setOf(bench.luna.id))
        bench.look()
        assertIs<AlertChange.Raised>(bench.changes.single())
        bench.outing = null
        bench.look()
        assertIs<AlertChange.Resolved>(bench.changes.last())
    }

    @Test
    fun `an outing without a list is for all`() {
        bench.rules = listOf(leash.copy(common = leash.common.copy(outingOnly = true)))
        bench.outing = Outing(OutingId("1"), "Ordesa", Samples.START)
        assertEquals(AlertPhase.ACTIVE, bench.walk(310, 320).last())
    }
}
