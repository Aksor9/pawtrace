package org.pawtrace.core.domain.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.settings.AutoSearch
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.AlertDetails
import org.pawtrace.core.model.AlertEvent
import org.pawtrace.core.model.AlertEventId
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioSettings
import org.pawtrace.core.model.RuleId
import org.pawtrace.core.model.Severity
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.SearchBench
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class SearchModeTest {
    private val clock = FakeClock(Samples.START)
    private val mesh = FakeMeshGateway()
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val alerts = InMemoryAlertRepository()
    private val logger = MaskingLogger(SecretMasker()) {}
    private val bench = SearchBench(subjects, nodes, positions, mesh, settings, clock)
    private val mode = bench.mode
    private val costs = bench.costs
    private val assistant = bench.assistant
    private val luna = Samples.subject("Luna")
    private val nala = Samples.subject("Nala")
    private val thor = Samples.subject("Thor")
    private val second = NodeNum(Samples.NODE.value + 1)

    /** Luna and Nala wear a collar, and Thor does not. */
    private suspend fun animalsExist() {
        subjects.saveSpecies(Samples.DOG)
        listOf(luna, nala, thor).forEach { subjects.save(it) }
        nodes.update(Node(Samples.NODE, hwModel = "TRACKER_T1000_E"))
        nodes.update(Node(second))
        nodes.assign(luna.id, Samples.NODE, clock.now())
        nodes.assign(nala.id, second, clock.now())
    }

    private fun connect(radio: RadioSettings?) {
        val info = GatewayInfo(NodeNum(9), "2.7.15", radio = radio)
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
    }

    private suspend fun leftOf(node: NodeNum): Duration? =
        bench.intervals
            .find(node)
            .getOrNull()
            ?.searchLeft(clock.now())

    private fun alert(
        id: String,
        severity: Severity = Severity.CRITICAL,
        details: AlertDetails = AlertDetails.Distance(700, 300),
    ) = AlertEvent(AlertEventId(id), RuleId("leash"), severity, clock.now(), luna.id, details = details)

    @Test
    fun `it is for one animal or for all of them`() =
        runTest {
            animalsExist()
            assertEquals(AppResult.Ok(Unit), mode.start(luna.id))
            assertEquals(30.minutes, leftOf(Samples.NODE))
            assertNull(leftOf(second))

            clock.advanceBy(5.minutes)
            assertEquals(AppResult.Ok(Unit), mode.start())
            assertEquals(listOf(30.minutes, 30.minutes), listOf(Samples.NODE, second).map { leftOf(it) })
            assertEquals(AppResult.Ok(Unit), mode.stop(nala.id))
            assertEquals(listOf(30.minutes, null), listOf(Samples.NODE, second).map { leftOf(it) })
            assertEquals(AppResult.Ok(Unit), mode.stop())
            assertNull(leftOf(Samples.NODE))
        }

    @Test
    fun `without a collar there is nobody to make faster`() =
        runTest {
            animalsExist()
            assertEquals(AppResult.Err(AppError.NotFound("collar")), mode.start(thor.id))
            assertEquals(AppResult.Err(AppError.NotFound("collar")), mode.check(thor.id))
        }

    @Test
    fun `what is not possible is not explained`() =
        runTest {
            animalsExist()
            assistant.handle(SearchRequest.Start(thor.id))
            assertNull(assistant.question.value)

            val info = GatewayInfo(NodeNum(9), "2.7.15", publicChannels = setOf(0))
            mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
            val refusal = AppResult.Err(AppError.PublicChannel)
            assertEquals(refusal, assistant.handle(SearchRequest.Start()))
            assertNull(assistant.question.value)

            // The other one is in a channel of its own.
            nodes.update(Node(second, lastHeardAt = clock.now()))
            positions.ingest(
                Samples.fix(minute = 0, node = second, subject = nala.id).copy(channel = ChannelRef(1, hash = null)),
            )
            assertEquals(AppResult.Ok(Unit), assistant.handle(SearchRequest.Start()))
            assertNotNull(assistant.question.value)
            assertEquals(refusal, assistant.handle(SearchRequest.Accept))
            assertEquals(listOf(null, 30.minutes), listOf(Samples.NODE, second).map { leftOf(it) })
        }

    @Test
    fun `it explains the cost only the first time`() =
        runTest {
            animalsExist()
            assistant.handle(SearchRequest.Start(luna.id))
            val question = assertNotNull(assistant.question.value)
            assertEquals(luna.id, question.target)
            assertEquals(30.minutes, question.duration)
            assertNull(leftOf(Samples.NODE))

            assistant.handle(SearchRequest.Decline)
            assertNull(assistant.question.value)
            assistant.handle(SearchRequest.Accept)
            assertNull(leftOf(Samples.NODE), "Nothing was asked")

            assistant.handle(SearchRequest.Start())
            assertNull(assertNotNull(assistant.question.value).target)
            assistant.handle(SearchRequest.Accept)
            assertNull(assistant.question.value)
            assertEquals(listOf(30.minutes, 30.minutes), listOf(Samples.NODE, second).map { leftOf(it) })

            assistant.handle(SearchRequest.Stop(luna.id))
            assistant.handle(SearchRequest.Start(luna.id))
            assertNull(assistant.question.value)
            assertEquals(30.minutes, leftOf(Samples.NODE))
        }

    @Test
    fun `the cost comes from the radio, the packets and the battery`() =
        runTest {
            animalsExist()
            assertEquals(FasterCost(15.seconds), costs.ofSearch(luna.id), "Nobody has said anything yet")

            connect(LONG_FAST)
            // From 100 to 92 % in four hours.
            repeat(9) { step ->
                val time = clock.now() - 4.hours + (30 * step).minutes
                bench.telemetry.add(Telemetry(Samples.NODE, time, batteryPct = 100 - step))
            }
            val cost = costs.ofSearch(luna.id)
            val radio = assertNotNull(cost.radio)
            assertEquals(722.944.milliseconds, radio.airtime)
            assertEquals(0.0482, radio.share, absoluteTolerance = 1e-4)
            assertEquals(0.0482, radio.total, absoluteTolerance = 1e-4)
            assertFalse(radio.isOverLimit)
            val battery = assertNotNull(cost.battery)
            assertEquals(46.0, battery.usual / 1.hours, absoluteTolerance = 0.1)
            // 2 % per hour are 14 mA. The radio adds 4.3 mA, and the GPS 12.
            assertEquals(0.92 * 700 / (14 + 118 * (0.72294 / 15 - 0.72294 / 60) + 12), battery.faster / 1.hours, 0.01)

            assertEquals(0.0964, assertNotNull(costs.ofSearch().radio).total, absoluteTolerance = 1e-4)
        }

    @Test
    fun `a collar with its factory settings sends less, and a slow mesh does not allow it`() =
        runTest {
            animalsExist()
            connect(LONG_FAST)
            positions.ingest(Samples.fix(minute = 0, subject = luna.id, packetId = 1))
            val plain = assertNotNull(costs.ofSearch(luna.id).radio)
            assertEquals(559.104.milliseconds, plain.airtime)

            connect(RadioSettings(bandwidthKhz = 125.0, spreadingFactor = 12, codingRate = 8, dutyCycle = 0.1))
            assertTrue(assertNotNull(costs.ofSearch(luna.id).radio).isOverLimit)
            connect(RadioSettings(bandwidthKhz = 125.0, spreadingFactor = 12, codingRate = 8))
            assertFalse(assertNotNull(costs.ofSearch(luna.id).radio).isOverLimit)
        }

    @Test
    fun `a critical alert starts it only if the user wants, and only once`() =
        runTest {
            animalsExist()
            alerts.record(alert("before"))
            clock.advanceBy(1.minutes)
            backgroundScope.launch { CriticalSearch(alerts, settings, mode, clock, logger).run() }
            alerts.record(alert("asks"))
            runCurrent()
            assertNull(leftOf(Samples.NODE))

            settings.set(Defaults.CMD_SEARCH_MODE_AUTO_ON_CRITICAL, AutoSearch.ALWAYS)
            alerts.record(alert("warning", Severity.WARNING))
            runCurrent()
            assertEquals(30.minutes, leftOf(Samples.NODE))

            mode.stop(luna.id)
            alerts.acknowledge(AlertEventId("asks"), clock.now())
            runCurrent()
            assertNull(leftOf(Samples.NODE), "The user has turned it off")

            alerts.record(alert("battery", details = AlertDetails.BatteryLevel(5)))
            runCurrent()
            assertNull(leftOf(Samples.NODE))
            alerts.record(alert("again"))
            runCurrent()
            assertEquals(30.minutes, leftOf(Samples.NODE))
            assertEquals(5, alerts.active.first().size)
        }

    private companion object {
        val LONG_FAST =
            RadioSettings(bandwidthKhz = 250.0, spreadingFactor = 11, codingRate = 5, dutyCycle = 0.1)
    }
}
