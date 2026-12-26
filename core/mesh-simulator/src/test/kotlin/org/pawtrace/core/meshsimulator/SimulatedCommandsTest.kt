package org.pawtrace.core.meshsimulator

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CollarControls
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The whole way of a command, from the button to the collar and back, without a radio (RF-ACT-01, RF-ACT-02). */
@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedCommandsTest {
    private val near = NodeNum(1001)
    private val far = NodeNum(1002)

    private class Bench(
        private val scope: TestScope,
        val gateway: SimulatedMeshGateway,
        val control: CollarControl,
    ) {
        suspend fun controls(collar: NodeNum): CollarControls {
            scope.runCurrent()
            return control.controls(collar).first()
        }
    }

    /** One collar answers in 5 s, and the other one is out of reach. */
    private suspend fun TestScope.bench(): Bench {
        val json =
            """
            {
              "id": "test", "seed": 1,
              "gateway": { "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0" },
              "user": { "start": [42.6955, 0.8520] },
              "nodes": [
                { "nodeNum": 1001, "longName": "Near", "positionIntervalSec": 600 },
                { "nodeNum": 1002, "longName": "Far", "positionIntervalSec": 600,
                  "events": [ { "type": "signal_loss", "atSec": 0, "durationSec": 3600 } ] }
              ],
              "commandResponses": { "requestPosition": { "delaySec": [5, 5] }, "sendText": { "delaySec": [3, 3] } }
            }
            """
        val start = Instant.parse("2026-01-01T10:00:00Z")
        val clock = Clock { start + testScheduler.currentTime.milliseconds }
        val gateway = SimulatedMeshGateway(backgroundScope, clock, ScenarioReader { json })
        val commands = InMemoryCommandRepository()
        val nodes = InMemoryNodeRepository()
        listOf(near, far).forEach { nodes.update(Node(it, hwModel = "TRACKER_T1000_E")) }
        val scheduler =
            CommandScheduler(
                gateway,
                commands,
                InMemoryIntervalRepository(),
                InMemorySettingsRepository(),
                clock,
                MaskingLogger(SecretMasker()) {},
                DefaultProtocolProfile.value,
                nodePins(),
            )
        backgroundScope.launch { scheduler.run() }
        gateway.connect(GatewayTarget.Simulated("test"), DefaultProtocolProfile.value)
        return Bench(this, gateway, CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock))
    }

    @Test
    fun `the collar answers with its position, and then it rests`() =
        runTest {
            val bench = bench()
            var positions = 0
            backgroundScope.launch {
                bench.gateway.events.collect {
                    if ((it as? MeshEvent.PositionReceived)?.fix?.nodeNum ==
                        near
                    ) {
                        positions++
                    }
                }
            }
            runCurrent()
            val before = positions
            assertEquals(AppResult.Ok(Unit), bench.control.requestPosition(near))
            assertEquals(
                CommandStatus.SENT,
                bench
                    .controls(near)
                    .position
                    ?.record
                    ?.status,
            )
            advanceTimeBy(6.seconds)
            assertEquals(
                CommandStatus.ANSWERED,
                bench
                    .controls(near)
                    .position
                    ?.record
                    ?.status,
            )
            assertEquals(before + 1, positions)
            assertEquals(AppResult.Err(AppError.CollarResting), bench.control.requestPosition(near))
            advanceTimeBy(3.minutes)
            assertEquals(AppResult.Ok(Unit), bench.control.requestPosition(near))
        }

    @Test
    fun `the collar confirms that it rings`() =
        runTest {
            val bench = bench()
            bench.control.ring(near)
            advanceTimeBy(4.seconds)
            val record = bench.controls(near).ring?.record
            assertEquals(CommandStatus.ACKNOWLEDGED, record?.status)
            assertEquals(true, record?.isFinished)
        }

    @Test
    fun `without reach there is no answer, and the user can ask again`() =
        runTest {
            val bench = bench()
            bench.control.requestPosition(far)
            advanceTimeBy(1.minutes)
            assertEquals(
                CommandStatus.EXPIRED,
                bench
                    .controls(far)
                    .position
                    ?.record
                    ?.status,
            )
            assertEquals(AppResult.Ok(Unit), bench.control.requestPosition(far))
        }
}
