package org.pawtrace.core.domain.tracking

import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.domain.freshness.Freshness
import org.pawtrace.core.domain.position.PositionUncertainty
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.PositionSource
import org.pawtrace.core.model.PublicKey
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SubjectStatusMonitorTest {
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val alerts = InMemoryAlertRepository()
    private val settings = InMemorySettingsRepository()
    private val intervals = InMemoryIntervalRepository()
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
    private val monitor = SubjectStatusMonitor(animals, alerts, settings, clock)

    private val luna = Samples.subject("Luna")

    private suspend fun lunaWearsATracker(batteryPct: Int? = null) {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(luna)
        nodes.update(Node(Samples.NODE, batteryPct = batteryPct))
        nodes.assign(luna.id, Samples.NODE, Samples.START)
    }

    private suspend fun heardAt(vararg minutes: Int) =
        minutes.forEach { positions.ingest(Samples.fix(it, subject = luna.id, packetId = it.toLong())) }

    private suspend fun status() = monitor.statuses.first().single()

    private fun check(test: suspend TestScope.() -> Unit) = runTest(testBody = test)

    @Test
    fun `an animal that was never heard has no data`() =
        check {
            lunaWearsATracker()
            assertEquals(SubjectStatus(luna, Freshness.NO_DATA, tracker = TrackerStatus()), status())
        }

    @Test
    fun `the user knows that the tracker has changed its key`() =
        check {
            lunaWearsATracker()
            nodes.update(Node(Samples.NODE, publicKey = PublicKey("b2xk")))
            assertFalse(status().isTrackerSuspect)
            nodes.update(Node(Samples.NODE, publicKey = PublicKey("bmV3")))
            assertTrue(status().isTrackerSuspect)
            nodes.trustNewKey(Samples.NODE, clock.now())
            assertFalse(status().isTrackerSuspect)
        }

    @Test
    fun `a position gets old although nothing arrives`() =
        check {
            lunaWearsATracker()
            heardAt(0)
            settings.set(Defaults.FRESH_TICK_SEC, 60)
            monitor.statuses.test {
                assertEquals(
                    Freshness.LIVE to Duration.ZERO,
                    awaitItem().single().let {
                        it.freshness to
                            it.position?.age
                    },
                )
                clock.advanceBy(2.minutes)
                assertEquals(
                    Freshness.DELAYED to 2.minutes,
                    awaitItem().single().let { it.freshness to it.position?.age },
                )
                clock.advanceBy(8.minutes)
                assertEquals(
                    Freshness.STALE to 10.minutes,
                    awaitItem().single().let { it.freshness to it.position?.age },
                )
            }
        }

    @Test
    fun `a new position changes the state at once`() =
        check {
            lunaWearsATracker()
            monitor.statuses.test {
                assertEquals(Freshness.NO_DATA, awaitItem().single().freshness)
                clock.advanceBy(1.minutes)
                heardAt(1)
                val status = expectMostRecentItem().single()
                assertEquals(Freshness.LIVE, status.freshness)
                assertEquals(Duration.ZERO, status.position?.age)
            }
        }

    @Test
    fun `the pace of the tracker counts more than the expected one`() =
        check {
            lunaWearsATracker()
            // One every 10 minutes, when the settings expect one per minute.
            heardAt(*IntArray(10) { it * 10 })
            clock.advanceBy(100.minutes)
            assertEquals(Freshness.LIVE, status().freshness)
        }

    @Test
    fun `the settings of the animal count more than the global ones`() =
        check {
            lunaWearsATracker()
            subjects.save(luna.copy(overrides = SubjectOverrides(expectedIntervalSec = 600)))
            heardAt(0)
            clock.advanceBy(10.minutes)
            assertEquals(Freshness.LIVE, status().freshness)
        }

    @Test
    fun `only a critical alert says that it is lost`() =
        check {
            lunaWearsATracker()
            heardAt(0)
            val alert = AlertEvent(AlertEventId("1"), RuleId("leash"), Severity.WARNING, Samples.START, luna.id)
            alerts.record(alert)
            assertEquals(Freshness.LIVE, status().freshness)
            alerts.record(alert.copy(severity = Severity.CRITICAL))
            assertEquals(Freshness.LOST, status().freshness)
            alerts.record(alert.copy(severity = Severity.CRITICAL, details = AlertDetails.BatteryLevel(5)))
            assertEquals(Freshness.LIVE, status().freshness)
            alerts.resolve(alert.id, Samples.START + 1.minutes)
            assertEquals(Freshness.LIVE, status().freshness)
        }

    @Test
    fun `the battery is that of the tracker it wears now`() =
        check {
            lunaWearsATracker(batteryPct = 20)
            assertEquals(Battery(20, isLow = true), status().battery)
            nodes.update(Node(NodeNum(2), batteryPct = 80))
            nodes.assign(luna.id, NodeNum(2), Samples.START + 1.minutes)
            assertEquals(Battery(80, isLow = false), status().battery)
            nodes.unassign(NodeNum(2), Samples.START + 2.minutes)
            assertNull(status().battery)
        }

    @Test
    fun `the uncertainty comes with the position`() =
        check {
            lunaWearsATracker()
            heardAt(0)
            assertEquals(PositionUncertainty.Unknown(), status().position?.uncertainty)
            positions.ingest(Samples.fix(1, subject = luna.id, packetId = 9).copy(pdop = 2.0))
            assertEquals(PositionUncertainty.Known(10.0), status().position?.uncertainty)
        }

    @Test
    fun `archived animals are not there`() =
        check {
            lunaWearsATracker()
            subjects.save(luna.copy(archived = true))
            assertEquals(emptyList(), monitor.statuses.first())
        }

    @Test
    fun `the worst is the one that needs attention, and then the oldest`() {
        fun status(
            name: String,
            freshness: Freshness,
            age: Duration? = null,
        ): SubjectStatus {
            val fix = Samples.fix(0, source = PositionSource.RADIO)
            val position = age?.let { LastPosition(fix, it, PositionUncertainty.Unknown()) }
            return SubjectStatus(Samples.subject(name), freshness, position)
        }

        val all =
            listOf(
                status("live", Freshness.LIVE, 5.seconds),
                status("delayed", Freshness.DELAYED, 2.minutes),
                status("no data", Freshness.NO_DATA),
                status("stale", Freshness.STALE, 10.minutes),
                status("staler", Freshness.STALE, 20.minutes),
                status("lost", Freshness.LOST, 1.minutes),
            )
        val expected = listOf("lost", "staler", "stale", "no data", "delayed", "live").map(::SubjectId)
        assertEquals(expected, all.sortedWith(SubjectStatus.WORST_FIRST).map { it.subject.id })
    }
}
