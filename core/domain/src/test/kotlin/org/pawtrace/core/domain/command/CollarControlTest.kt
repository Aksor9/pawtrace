package org.pawtrace.core.domain.command

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CollarControlTest {
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val nodes = InMemoryNodeRepository()
    private val collar = Samples.NODE
    private val done = AppResult.Ok(Unit)

    private suspend fun TestScope.control(hwModel: String? = "TRACKER_T1000_E"): CollarControl {
        val clock = { Samples.START + testScheduler.currentTime.milliseconds }
        val scheduler =
            CommandScheduler(
                mesh,
                commands,
                InMemoryIntervalRepository(),
                InMemorySettingsRepository(),
                clock,
                MaskingLogger(SecretMasker()) {},
                DefaultProtocolProfile.value,
                nodePins(),
            )
        backgroundScope.launch { scheduler.run() }
        nodes.update(Node(collar, hwModel = hwModel))
        return CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock)
    }

    private suspend fun TestScope.answer(status: CommandStatus) {
        runCurrent()
        mesh.events.emit(MeshEvent.CommandResult(CommandHandle(CommandId(1), collar), status))
        runCurrent()
    }

    @ParameterizedTest
    @CsvSource("TRACKER_T1000_E, true", "HELTEC_V3, false", ", false")
    fun `only a model that is known to sound can ring`(
        hwModel: String?,
        rings: Boolean,
    ) = runTest { assertEquals(rings, control(hwModel).controls(collar).first().hasBuzzer) }

    @Test
    fun `a collar that has just answered rests, and the app says until when`() =
        runTest {
            mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            val control = control()
            assertEquals(done, control.requestPosition(collar))
            advanceTimeBy(10.seconds)
            answer(CommandStatus.ANSWERED)
            val controls = control.controls(collar)
            assertEquals(Samples.START + 10.seconds + 3.minutes, controls.first().restsUntil)
            assertEquals(AppResult.Err(AppError.CollarResting), control.requestPosition(collar))
            controls.test {
                assertEquals(CommandStatus.ANSWERED, awaitItem().position?.record?.status)
                assertNull(awaitItem().restsUntil)
                assertEquals(done, control.requestPosition(collar))
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(190.seconds.inWholeMilliseconds, testScheduler.currentTime)
        }

    @Test
    fun `without an answer, the user can ask again at once`() =
        runTest {
            mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            val control = control()
            control.requestPosition(collar)
            answer(CommandStatus.FAILED)
            assertNull(control.controls(collar).first().restsUntil)
            assertEquals(done, control.requestPosition(collar))
            runCurrent()
            assertEquals(2, mesh.positionRequests.size)
        }

    @Test
    fun `an unknown model has no known rest`() =
        runTest {
            mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            val control = control(hwModel = null)
            control.requestPosition(collar)
            answer(CommandStatus.ANSWERED)
            assertEquals(done, control.requestPosition(collar))
        }

    @Test
    fun `each command says why it waits`() =
        runTest {
            val control = control()
            control.ring(collar)
            runCurrent()
            val controls = control.controls(collar).first()
            assertEquals(CommandWait.NoGateway, controls.ring?.wait)
            assertNull(controls.position)
            mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
            runCurrent()
            assertNull(
                control
                    .controls(collar)
                    .first()
                    .ring
                    ?.wait,
            )
        }
}
