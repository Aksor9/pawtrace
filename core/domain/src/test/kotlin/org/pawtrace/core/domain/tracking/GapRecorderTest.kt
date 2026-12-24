package org.pawtrace.core.domain.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.TrackingGap
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class GapRecorderTest {
    private val outing = Outing(OutingId("1"), "Morning", Samples.START)
    private val outings = InMemoryOutingRepository()
    private val nodes = InMemoryNodeRepository()
    private val gateway = FakeMeshGateway()
    private val clock = FakeClock(Samples.START + 60.minutes)
    private val recorder = GapRecorder(outings, nodes, gateway, clock)

    private fun at(minute: Int): Instant = Samples.START + minute.minutes

    private suspend fun gaps() = outings.gaps(outing.id).first()

    @Test
    fun `the gap goes from the death of the app until it reaches the gateway again`() =
        runTest {
            outings.start(outing)
            nodes.update(Node(Samples.NODE, lastHeardAt = at(40)))
            backgroundScope.launch { recorder.run(lastExit = at(45)) }
            runCurrent()
            assertEquals(listOf(TrackingGap(at(45))), gaps())
            clock.advanceBy(2.minutes)
            gateway.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            runCurrent()
            assertEquals(listOf(TrackingGap(at(45), at(62))), gaps())
        }

    @Test
    fun `if Android does not know when it died, it is after the last thing that it heard`() =
        runTest {
            outings.start(outing)
            nodes.update(Node(Samples.NODE, lastHeardAt = at(40)))
            // The clock of a node can be wrong.
            nodes.update(Node(NodeNum(7), lastHeardAt = at(600)))
            backgroundScope.launch { recorder.run(lastExit = null) }
            runCurrent()
            assertEquals(listOf(TrackingGap(at(40))), gaps())
        }

    @Test
    fun `an older death has nothing to do with this outing`() =
        runTest {
            outings.start(outing)
            backgroundScope.launch { recorder.run(lastExit = at(-600)) }
            runCurrent()
            assertEquals(listOf(TrackingGap(at(0))), gaps())
        }

    @Test
    fun `without an outing nothing was lost`() =
        runTest {
            recorder.run(lastExit = at(45))
            outings.start(outing)
            assertEquals(emptyList(), gaps())
        }
}
