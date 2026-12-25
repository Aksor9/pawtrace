package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.alert.AlertInputs
import org.pawtrace.core.domain.alert.AlertMonitor
import org.pawtrace.core.domain.alert.addMissingRules
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPlaceRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** What the rules of the app say about an outing with each scenario, from the packets to the alerts. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScenarioAlertsTest {
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository()
    private val alerts = InMemoryAlertRepository()
    private val logger = MaskingLogger(SecretMasker()) {}

    private suspend fun TestScope.alertsOf(
        scenarioId: String,
        duration: Duration,
    ): List<AlertEvent> {
        val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
        val scenario = assertNotNull(ScenarioReader().find(scenarioId).getOrNull())
        subjects.saveSpecies(Samples.DOG)
        scenario.collars.forEach { (num, name) ->
            val subject = Samples.subject(name)
            subjects.save(subject)
            nodes.update(Node(num, longName = name))
            nodes.assign(subject.id, num, Samples.START)
        }
        alerts.addMissingRules()
        outings.start(Outing(OutingId("1"), scenarioId, Samples.START))

        val gateway = SimulatedMeshGateway(backgroundScope, clock)
        val attribution = PositionAttribution(nodes, outings, groupChannel = { null })
        val pipeline =
            IngestionPipeline(positions, nodes, InMemoryTelemetryRepository(), attribution, settings, logger)
        backgroundScope.launch { pipeline.run(gateway.events) }
        val animals = AnimalRecords(subjects, nodes, positions, InMemoryIntervalRepository(), settings)
        val phone = SimulatedLocationSource(scenario, clock)
        val locator = UserLocator(phone, gateway, positions, FakeBatterySaver(), settings, clock)
        val inputs = AlertInputs(animals, outings, InMemoryPlaceRepository(), gateway, locator, settings, clock)
        backgroundScope.launch { AlertMonitor(inputs, alerts, FakeNotifier(), logger).run() }
        runCurrent()
        gateway.connect(GatewayTarget.Simulated(scenarioId), DefaultProtocolProfile.value)
        advanceTimeBy(duration)
        return alerts.events.first()
    }

    private fun List<AlertEvent>.of(rule: String) = filter { it.ruleId.value == rule }

    @Test
    fun `a factory collar that keeps its pace is never without signal`() =
        runTest {
            val events = alertsOf("factory-collar", 6.hours)
            assertTrue(positions.latest.first().isNotEmpty())
            assertEquals(emptyList(), events.of("stale"))
        }

    @Test
    fun `a dog that gets lost gives a leash alert, and then one of no signal`() =
        runTest {
            val events = alertsOf("lost-dog", 60.minutes)
            assertTrue(events.of("leash").isNotEmpty())
            assertTrue(events.of("stale").isNotEmpty())
        }

    @Test
    fun `a collar that falls off is an alert, and a dog that walks is not`() =
        runTest {
            val events = alertsOf("collar-dropped", 60.minutes).of("immobile")
            val dropped = nodes.assignments.first().single { it.nodeNum == NodeNum(1001) }
            assertEquals(dropped.subjectId, events.single().subjectId)
            // It fell at minute 20, and it has to be still for 20 more.
            val delay = events.single().triggeredAt - Samples.START
            assertTrue(delay in 40.minutes..45.minutes, "$delay")
        }

    @Test
    fun `of four cuts of the gateway, only the long one is an alert, and none is the fault of the animals`() =
        runTest {
            val events = alertsOf("gateway-flaps", 60.minutes)
            assertFalse(events.of("gateway").single().isActive)
            assertEquals(emptyList(), events.of("stale"))
        }
}
