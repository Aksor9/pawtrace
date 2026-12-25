package org.pawtrace.core.domain.outing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.activity.ActivityStats
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.OutingCut
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.testing.contract.Samples
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class OutingJournalTest {
    private fun check(test: suspend OutingBench.(TestScope) -> Unit) = runTest { OutingBench().setUp().test(this) }

    private suspend fun OutingBench.summary() = assertNotNull(journal.summary(outing.id).first())

    /** RF-SAL-03. */
    @Test
    fun `it tells how far each animal went, how long it lasted and what happened`() =
        check { scope ->
            outings.start(outing)
            listOf(0.0, 100.0, 200.0).forEach {
                hear(nala, it)
                walk(toEastM = 0.0)
                clock.advanceBy(1.minutes)
            }
            val alert =
                AlertEvent(AlertEventId("1"), RuleId("leash"), Severity.WARNING, clock.now(), nala.id, outing.id)
            alerts.record(alert.copy(id = AlertEventId("2"), triggeredAt = clock.now() + 1.minutes))
            alerts.record(alert)
            alerts.record(alert.copy(id = AlertEventId("3"), outingId = null))
            outings.finish(outing.id, Samples.START + 4.minutes)
            assertEquals(listOf(null, null), summary().animals.map { it.stats }, "Nobody has computed it yet")
            scope.backgroundScope.launch { computer.run() }
            scope.runCurrent()

            val summary = summary()
            assertEquals(4.minutes, summary.duration)
            assertEquals(listOf("1", "2"), summary.alerts.map { it.event.id.value })
            assertEquals(listOf(luna, nala), summary.animals.map { it.subject })
            val (quiet, walker) = summary.animals
            val stats = assertNotNull(walker.stats)
            assertEquals(200.0, stats.distanceM, 0.5)
            assertEquals(200.0, assertNotNull(stats.farthestM), 0.5)
            assertEquals(50, stats.quality.coveragePct)
            assertEquals(ActivityStats(), quiet.stats)
            assertEquals(3, summary.user?.quality?.fixes)
        }

    @Test
    fun `it also tells it while the outing goes on`() =
        check {
            outings.start(outing)
            hear(nala, 0.0)
            clock.advanceBy(2.hours)
            assertEquals(2.hours, summary().duration)
            assertEquals(listOf(0, 1), summary().animals.map { it.stats?.quality?.fixes })
            clock.setTo(Samples.START - 1.hours)
            assertEquals(Duration.ZERO, summary().duration)
        }

    @Test
    fun `it says how long the app was closed`() =
        check {
            outings.start(outing)
            outings.openGap(outing.id, Samples.START + 10.minutes)
            outings.closeGap(outing.id, Samples.START + 15.minutes)
            outings.openGap(outing.id, Samples.START + 30.minutes)
            clock.setTo(Samples.START + 40.minutes)
            assertEquals(15.minutes, summary().interruption)
        }

    @Test
    fun `an archived animal was there, and one that did not go was not`() =
        check {
            outings.start(outing.copy(subjects = setOf(nala.id)))
            subjects.save(nala.copy(archived = true))
            assertEquals(listOf("Nala"), summary().animals.map { it.subject.name })
        }

    @Test
    fun `an animal that the user left out has no numbers`() =
        check {
            outings.start(outing)
            outings.edit(outing.copy(cut = OutingCut(subjects = setOf(luna.id))))
            val (left, other) = summary().animals
            assertTrue(left.isLeftOut && left.stats == null)
            assertTrue(!other.isLeftOut && other.stats != null)
        }

    @Test
    fun `an outing that does not exist has no summary`() = check { assertNull(journal.summary(OutingId("9")).first()) }
}
