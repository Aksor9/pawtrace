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
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserPlaceSource
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** The way from the packets of the gateway to what the user sees about it (RF-CON-11). */
@OptIn(ExperimentalCoroutinesApi::class)
class GatewayWithTheUserTest {
    private val settings = InMemorySettingsRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val telemetry = InMemoryTelemetryRepository()

    /** A phone that does not know where it is. */
    private val phone = FakeLocationSource().apply { availability.value = LocationAvailability.NO_PERMISSION }

    private suspend fun TestScope.walk(clock: Clock): SimulatedMeshGateway {
        val gateway = SimulatedMeshGateway(backgroundScope, clock)
        val attribution = PositionAttribution(nodes, InMemoryOutingRepository(), groupChannel = { null })
        val pipeline =
            IngestionPipeline(positions, nodes, telemetry, attribution, settings, MaskingLogger(SecretMasker()) {})
        backgroundScope.launch { pipeline.run(gateway.events) }
        runCurrent()
        gateway.connect(GatewayTarget.Simulated("demo"), DefaultProtocolProfile.value)
        advanceTimeBy(10.minutes)
        return gateway
    }

    @Test
    fun `without a phone position, distances are measured from the gateway, and it says so`() =
        runTest {
            val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
            val gateway = walk(clock)
            val locator = UserLocator(phone, gateway, positions, FakeBatterySaver(), settings, clock)
            val whereabouts = locator.whereabouts(LocationUse.MAP).first { it.place != null }
            val place = assertNotNull(whereabouts.place)
            assertEquals(UserPlaceSource.GATEWAY, place.source)
            assertTrue(place.age <= 1.minutes, "It is ${place.age} old")
            val scenario = assertNotNull(ScenarioReader().find("demo").getOrNull())
            val collar = NodeNum(scenario.nodes.first().nodeNum)
            val animal = assertNotNull(positions.latestOf(collar).first())
            assertTrue(Geodesy.distanceM(place.location.position, animal.position) in 1.0..2_000.0)
        }

    @Test
    fun `its battery and its channel are known since the start`() =
        runTest {
            val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
            val status = GatewayMonitor(walk(clock), telemetry, settings).status.first()
            assertEquals(77, status.battery?.percent)
            assertEquals(6f, status.channelUtilizationPct)
        }
}
