package org.pawtrace.core.domain.alert

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.LogLevel
import org.pawtrace.core.common.Logger
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertRule
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Geofence
import org.pawtrace.core.model.GeofenceId
import org.pawtrace.core.model.GeofenceTrigger
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.RuleCommon
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** From what is stored to what the user is told, with the rules that the app comes with. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlertMonitorTest {
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository()
    private val alerts = InMemoryAlertRepository()
    private val places = InMemoryPlaceRepository()
    private val settings = InMemorySettingsRepository()
    private val gateway = FakeMeshGateway()
    private val phone = FakeLocationSource()
    private val notifier = FakeNotifier()
    private val warnings = mutableListOf<String>()
    private val logger =
        object : Logger {
            override fun log(
                level: LogLevel,
                tag: String,
                message: String,
                throwable: Throwable?,
            ) {
                if (level == LogLevel.WARN) warnings += message
            }
        }

    private val luna = Samples.subject("Luna")
    private var packets = 0L

    private fun monitor(): AlertMonitor {
        val locator = UserLocator(phone, gateway, positions, FakeBatterySaver(), settings, clock)
        val animals = AnimalRecords(subjects, nodes, positions, InMemoryIntervalRepository(), settings)
        val inputs = AlertInputs(animals, outings, places, gateway, locator, settings, clock)
        return AlertMonitor(inputs, alerts, notifier, logger)
    }

    private fun TestScope.watch(): Job = backgroundScope.launch { monitor().run() }.also { runCurrent() }

    private suspend fun leave() {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(luna)
        nodes.update(Node(Samples.NODE))
        nodes.assign(luna.id, Samples.NODE, Samples.START)
        alerts.addMissingRules()
        outings.start(Outing(OutingId("1"), "Ordesa", Samples.START))
        gateway.connectionState.value =
            ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(NodeNum(1), "2.7.0"))
    }

    /** A new position, some seconds after the last one. */
    private suspend fun TestScope.hearAt(distanceM: Double) {
        pass(5.seconds)
        val place = Geodesy.destination(Samples.PLACE, bearingDeg = 90.0, distanceM)
        positions.ingest(
            Samples
                .fix(0, subject = luna.id, packetId = ++packets)
                .copy(position = place, fixTime = clock.now(), rxTime = clock.now()),
        )
        runCurrent()
    }

    private suspend fun TestScope.standHere() {
        phone.deliver(UserLocation(Samples.PLACE, clock.now()))
        runCurrent()
    }

    private fun TestScope.pass(time: Duration) {
        clock.advanceBy(time)
        advanceTimeBy(time)
        runCurrent()
    }

    private suspend fun event(): AlertEvent = alerts.events.first().single()

    @Test
    fun `an animal that goes away is stored and told, and it ends when it comes back`() =
        runTest {
            leave()
            watch()
            standHere()
            hearAt(400.0)
            assertTrue(notifier.shown.isEmpty())
            hearAt(410.0)
            val shown = notifier.shown.single()
            assertEquals("Luna", shown.subjectName)
            assertEquals(RuleId("leash"), shown.event.ruleId)
            assertEquals(shown.event, event())
            assertEquals(AlertDetails.Distance(distanceM = 410, limitM = 300), shown.event.details)
            assertEquals(OutingId("1"), shown.event.outingId)

            repeat(2) { hearAt(10.0) }
            assertTrue(notifier.shown.isEmpty())
            assertEquals(clock.now(), event().resolvedAt)
        }

    @Test
    fun `an acknowledgement removes the notification, and what is worse shows it again`() =
        runTest {
            leave()
            watch()
            standHere()
            repeat(2) { hearAt(400.0) }
            alerts.acknowledge(event().id, clock.now())
            runCurrent()
            assertTrue(notifier.shown.isEmpty())
            assertTrue(event().isActive)
            repeat(2) { hearAt(600.0) }
            assertEquals(Severity.CRITICAL, event().severity)
            assertNull(event().acknowledgedAt)
            assertEquals(event(), notifier.shown.single().event)
        }

    @Test
    fun `a snoozed alert leaves the screen and comes back`() =
        runTest {
            leave()
            watch()
            standHere()
            repeat(2) { hearAt(400.0) }
            alerts.snooze(event().id, clock.now() + 5.minutes)
            runCurrent()
            assertTrue(notifier.shown.isEmpty())
            pass(4.minutes)
            assertTrue(notifier.shown.isEmpty())
            pass(1.minutes)
            assertEquals(event(), notifier.shown.single().event)
        }

    @Test
    fun `after the app was closed, the same alert goes on`() =
        runTest {
            leave()
            val first = watch()
            standHere()
            repeat(2) { hearAt(400.0) }
            val before = event()
            first.cancel()
            runCurrent()
            watch()
            standHere()
            hearAt(410.0)
            assertEquals(before, event())
            repeat(2) { hearAt(10.0) }
            assertFalse(event().isActive)
        }

    @Test
    fun `silence is noticed although nothing arrives`() =
        runTest {
            leave()
            nodes.update(Node(Samples.NODE, batteryPct = 10))
            watch()
            hearAt(0.0)
            val heardAt = clock.now()
            // It is the battery, which counts since the beginning.
            assertEquals(AlertDetails.BatteryLevel(10), event().details)
            repeat(125) { pass(10.seconds) }
            val silence = assertNotNull(alerts.active.first().find { it.ruleId == RuleId("stale") })
            assertEquals(AlertDetails.Silence(heardAt), silence.details)
            // Nobody knows its pace yet, so it needed 20 minutes.
            assertTrue(silence.triggeredAt - heardAt in 20.minutes..21.minutes)
        }

    @Test
    fun `a cut of the connection counts from its beginning, whatever the attempts`() =
        runTest {
            leave()
            watch()
            val target = GatewayTarget.Simulated("walk")
            repeat(12) { attempt ->
                gateway.connectionState.value =
                    if (attempt % 2 ==
                        0
                    ) {
                        ConnectionState.Reconnecting(target, attempt)
                    } else {
                        ConnectionState.Connecting(target)
                    }
                runCurrent()
                pass(10.seconds)
            }
            assertEquals(AlertDetails.Silence(Samples.START), event().details)
            gateway.connect(target, DefaultProtocolProfile.value)
            runCurrent()
            assertFalse(event().isActive)
        }

    @Test
    fun `the GPS of the phone only works while a rule needs it`() =
        runTest {
            leave()
            watch()
            assertTrue(phone.isOn)
            outings.finish(OutingId("1"), clock.now())
            runCurrent()
            assertFalse(phone.isOn)
        }

    @Test
    fun `the zones and the markers of the user reach the rules`() =
        runTest {
            leave()
            val house = Geofence(GeofenceId("house"), "House", Geofence.Shape.Circle(Samples.PLACE, 100.0))
            places.saveGeofences(listOf(house))
            val common = RuleCommon(RuleId("mine"), Severity.WARNING)
            alerts.saveRule(AlertRule.GeofenceCrossing(common, house.id, GeofenceTrigger.EXIT))
            watch()
            repeat(3) { hearAt(200.0) }
            assertEquals(AlertDetails.Crossing("House", GeofenceTrigger.EXIT), event().details)

            // The zone is bigger now, so the animal is inside again.
            places.saveGeofences(listOf(house.copy(shape = Geofence.Shape.Circle(Samples.PLACE, 300.0))))
            runCurrent()
            assertFalse(event().isActive)
        }

    @Test
    fun `a rule that looks back gets all the positions that it needs`() =
        runTest {
            leave()
            watch()
            // It speaks every 5 seconds, so these are 20 minutes.
            repeat(20 * 12) {
                standHere()
                hearAt(250.0)
            }
            assertTrue(notifier.shown.isEmpty())
            hearAt(250.0)
            assertEquals(RuleId("immobile"), event().ruleId)
            assertEquals(AlertDetails.Stillness(Samples.START + 5.seconds, distanceM = 250), event().details)

            val common = RuleCommon(RuleId("run"), Severity.INFO)
            alerts.saveRule(AlertRule.Speed(common, thresholdKmh = 18, sustainedFor = 3.minutes))
            val runs = alerts.events.map { all -> all.filter { it.ruleId == RuleId("run") } }
            repeat(3 * 12 - 1) { hearAt(250.0 + 30 * it) }
            assertTrue(runs.first().isEmpty())
            repeat(2) { hearAt(1_300.0 + 30 * it) }
            assertEquals(1, runs.first().size)
        }

    @Test
    fun `without permission to notify, the alert is stored anyway and only once`() =
        runTest {
            leave()
            notifier.allowed = false
            watch()
            standHere()
            repeat(5) { hearAt(400.0) }
            assertTrue(event().isActive)
            assertEquals(1, warnings.size)
        }

    @Test
    fun `the default rules come back only if they are missing`() =
        runTest {
            alerts.addMissingRules()
            assertEquals(DefaultAlertRules.all.toSet(), alerts.rules.first().toSet())
            val own = DefaultAlertRules.all.last()
            val off = (own as AlertRule.LowBattery).copy(common = own.common.copy(enabled = false))
            alerts.saveRule(off)
            alerts.addMissingRules()
            assertTrue(off in alerts.rules.first())
            assertTrue(DefaultAlertRules.contains(RuleId("leash")))
            assertFalse(DefaultAlertRules.contains(RuleId("mine")))
        }
}
