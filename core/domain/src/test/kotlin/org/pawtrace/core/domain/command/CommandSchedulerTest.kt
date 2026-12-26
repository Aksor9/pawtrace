package org.pawtrace.core.domain.command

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
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CommandSchedulerTest {
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val settings = InMemorySettingsRepository()
    private val collar = Samples.NODE

    private suspend fun connect() = mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)

    private fun TestScope.scheduler(gateway: MeshGateway = mesh): CommandScheduler {
        val clock = { Samples.START + testScheduler.currentTime.milliseconds }
        val scheduler =
            CommandScheduler(
                gateway,
                commands,
                intervals,
                settings,
                clock,
                MaskingLogger(SecretMasker()) {
                },
                DefaultProtocolProfile.value,
                nodePins(),
            )
        backgroundScope.launch { scheduler.run() }
        runCurrent()
        return scheduler
    }

    private suspend fun CommandScheduler.ask(
        node: NodeNum = collar,
        type: CommandType = CommandType.REQUEST_POSITION,
        priority: CommandPriority = CommandPriority.USER,
    ) = assertIs<AppResult.Ok<CommandRecordId>>(submit(node, type, priority)).value

    private suspend fun status(id: CommandRecordId) = record(id).status

    private suspend fun record(id: CommandRecordId) = assertIs<AppResult.Ok<CommandRecord>>(commands.find(id)).value

    /** The gateway numbers its commands from 1. */
    private suspend fun TestScope.answer(
        command: Long,
        status: CommandStatus,
        node: NodeNum = collar,
    ) {
        mesh.events.emit(MeshEvent.CommandResult(CommandHandle(CommandId(command), node), status))
        runCurrent()
    }

    @Test
    fun `a position request goes from the queue to its answer`() =
        runTest {
            connect()
            val id = scheduler().ask()
            runCurrent()
            assertEquals(listOf(collar), mesh.positionRequests)
            assertEquals(CommandStatus.SENT, status(id))
            answer(1, CommandStatus.ACKNOWLEDGED)
            assertEquals(CommandStatus.ACKNOWLEDGED, status(id))
            answer(1, CommandStatus.ANSWERED)
            assertEquals(CommandStatus.ANSWERED, status(id))
            assertEquals(emptyList(), commands.unfinished.first())
        }

    @Test
    fun `ringing sends the bell, and ends when the mesh confirms it`() =
        runTest {
            connect()
            val id = scheduler().ask(type = CommandType.RING)
            runCurrent()
            assertEquals(listOf(collar to "\u0007"), mesh.texts)
            answer(1, CommandStatus.ACKNOWLEDGED)
            assertEquals(emptyList(), commands.unfinished.first())
            assertEquals(CommandStatus.ACKNOWLEDGED, status(id))
        }

    @Test
    fun `without a gateway it waits, and says why`() =
        runTest {
            val scheduler = scheduler()
            val id = scheduler.ask()
            runCurrent()
            assertEquals(mapOf<_, CommandWait>(id to CommandWait.NoGateway), scheduler.waits.value)
            connect()
            runCurrent()
            assertEquals(CommandStatus.SENT, status(id))
            assertEquals(emptyMap(), scheduler.waits.value)
        }

    @Test
    fun `what can not be sent in its time expires`() =
        runTest {
            val id = scheduler().ask()
            advanceTimeBy(Defaults.CMD_TIMEOUT_SEC.default.seconds)
            assertEquals(CommandStatus.QUEUED, status(id))
            runCurrent()
            assertEquals(CommandStatus.EXPIRED, status(id))
            assertNull(record(id).sentAt)
        }

    @Test
    fun `without news from the collar, the wait has an end`() =
        runTest {
            connect()
            val id = scheduler().ask()
            advanceTimeBy(Defaults.CMD_TIMEOUT_SEC.default.seconds + 1.milliseconds)
            assertEquals(CommandStatus.EXPIRED, status(id))
            answer(1, CommandStatus.ANSWERED)
            assertEquals(CommandStatus.EXPIRED, status(id))
        }

    @Test
    fun `the budget stops the next one, and explains it`() =
        runTest {
            settings.set(Defaults.CMD_MAX_PER_MINUTE, 2)
            connect()
            val scheduler = scheduler()
            val ids = (1L..3).map { scheduler.ask(NodeNum(it + 1)) }
            advanceTimeBy(30.seconds)
            assertEquals(listOf(NodeNum(2), NodeNum(3)), mesh.positionRequests)
            val wait = CommandWait.Budget(Samples.START + 1.minutes, maxPerMinute = 2)
            assertEquals(mapOf<_, CommandWait>(ids[2] to wait), scheduler.waits.value)
        }

    @Test
    fun `the budget counts what was sent before the app was closed`() =
        runTest {
            settings.set(Defaults.CMD_MAX_PER_MINUTE, 1)
            connect()
            val before =
                CommandRecord(
                    CommandRecordId("before"),
                    NodeNum(5),
                    CommandType.RING,
                    CommandPriority.USER,
                    Samples.START - 20.seconds,
                ).moveTo(CommandStatus.SENT, Samples.START - 20.seconds)
            commands.save(before.moveTo(CommandStatus.ACKNOWLEDGED, Samples.START - 10.seconds))
            val id = scheduler().ask()
            advanceTimeBy(40.seconds)
            assertEquals(emptyList(), mesh.positionRequests)
            runCurrent()
            assertEquals(CommandStatus.SENT, status(id))
        }

    @Test
    fun `nothing is sent while the queue of the gateway is full`() =
        runTest {
            connect()
            val scheduler = scheduler()
            mesh.events.emit(MeshEvent.QueueReported(free = 0))
            val id = scheduler.ask()
            runCurrent()
            assertEquals(mapOf<_, CommandWait>(id to CommandWait.GatewayBusy), scheduler.waits.value)
            mesh.events.emit(MeshEvent.QueueReported(free = 1))
            runCurrent()
            assertEquals(CommandStatus.SENT, status(id))
        }

    @Test
    fun `asking twice sends once, and the search gives it priority`() =
        runTest {
            val scheduler = scheduler()
            val id = scheduler.ask(priority = CommandPriority.CONFIGURATION)
            assertEquals(id, scheduler.ask(priority = CommandPriority.SEARCH))
            assertEquals(id, scheduler.ask())
            assertEquals(CommandPriority.SEARCH, record(id).priority)
            scheduler.ask(type = CommandType.RING)
            connect()
            runCurrent()
            assertEquals(1 to 1, mesh.positionRequests.size to mesh.texts.size)
        }

    @Test
    fun `if the gateway refuses it, it fails with the reason`() =
        runTest {
            connect()
            val refusing =
                object : MeshGateway by mesh {
                    override suspend fun requestPosition(node: NodeNum) = AppResult.Err(AppError.InvalidInput("node"))
                }
            val id = scheduler(refusing).ask()
            runCurrent()
            assertEquals(CommandStatus.FAILED to "GEN-002", record(id).run { status to errorCode })
        }

    @Test
    fun `what can not be written is not sent`() =
        runTest {
            val scheduler = scheduler()
            scheduler.ask()
            commands.failure = AppResult.Err(AppError.Storage("save"))
            connect()
            runCurrent()
            assertEquals(emptyList(), mesh.positionRequests)
            assertIs<AppResult.Err>(scheduler.submit(NodeNum(5), CommandType.RING))
        }
}
