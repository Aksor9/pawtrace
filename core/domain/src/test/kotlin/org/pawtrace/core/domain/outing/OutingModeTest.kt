package org.pawtrace.core.domain.outing

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.getOrNull
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.search.FasterCost
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.RadioSettings
import org.pawtrace.core.model.SubjectId
import org.pawtrace.core.model.Telemetry
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.SearchBench
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class OutingModeTest {
    private val clock = FakeClock(Samples.START)
    private val mesh = FakeMeshGateway()
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val bench = SearchBench(subjects, nodes, InMemoryPositionRepository(nodes), mesh, settings, clock)
    private val mode = bench.outingMode
    private val luna = Samples.subject("Luna")

    private suspend fun lunaWearsACollar() {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(luna)
        nodes.update(Node(Samples.NODE, hwModel = "TRACKER_T1000_E"))
        nodes.assign(luna.id, Samples.NODE, clock.now())
    }

    /** With `LONG_FAST` in Europe. */
    private fun connect(publicChannels: Set<Int> = emptySet()) {
        val radio = RadioSettings(bandwidthKhz = 250.0, spreadingFactor = 11, codingRate = 5, dutyCycle = 0.1)
        val info = GatewayInfo(NodeNum(9), "2.7.15", radio = radio, publicChannels = publicChannels)
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
    }

    private suspend fun ownMode(): Boolean? =
        subjects.subjects
            .first()
            .single()
            .overrides.outingModeEnabled

    @Test
    fun `it says what an outing costs to the collar that the animal wears`() =
        runTest {
            lunaWearsACollar()
            assertEquals(AppResult.Ok(FasterCost(30.seconds)), mode.costOf(luna.id), "Nobody has said anything yet")
            connect()
            // From 100 to 92 % in four hours.
            repeat(9) { step ->
                val time = clock.now() - 4.hours + (30 * step).minutes
                bench.telemetry.add(Telemetry(Samples.NODE, time, batteryPct = 100 - step))
            }
            val cost = assertNotNull(mode.costOf(luna.id).getOrNull())
            val radio = assertNotNull(cost.radio)
            assertEquals(722.944.milliseconds, radio.airtime)
            assertEquals(0.0241, radio.share, absoluteTolerance = 1e-4)
            val battery = assertNotNull(cost.battery)
            assertEquals(46.0, battery.usual / 1.hours, absoluteTolerance = 0.1)
            // 2 % per hour are 14 mA. The radio adds 1.4 mA, and the GPS 12.
            assertEquals(0.92 * 700 / (14 + 118 * (0.72294 / 30 - 0.72294 / 60) + 12), battery.faster / 1.hours, 0.01)
        }

    @Test
    fun `with a collar that nobody has worn it only knows the radio`() =
        runTest {
            connect()
            for (collar in listOf(null, NodeNum(77))) {
                val cost = assertNotNull(mode.costWith(collar).getOrNull())
                assertEquals(722.944.milliseconds, cost.radio?.airtime)
                assertNull(cost.battery)
            }
        }

    @Test
    fun `in a public channel it is not offered`() =
        runTest {
            lunaWearsACollar()
            connect(publicChannels = setOf(0))
            assertEquals(AppResult.Err(AppError.PublicChannel), mode.costOf(luna.id))
            assertTrue(mode.costWith(null) is AppResult.Ok, "There is no collar yet")
        }

    @Test
    fun `an animal only keeps what is different for it`() =
        runTest {
            lunaWearsACollar()
            assertEquals(AppResult.Ok(Unit), mode.set(luna.id, isOn = true))
            assertEquals(true, ownMode())
            mode.set(luna.id, isOn = false)
            assertNull(ownMode())
            settings.set(Defaults.CMD_OUTING_MODE_ENABLED, true)
            mode.set(luna.id, isOn = false)
            assertEquals(false, ownMode())
            assertEquals(AppResult.Err(AppError.NotFound("animal")), mode.set(SubjectId("nobody"), isOn = true))
        }
}
