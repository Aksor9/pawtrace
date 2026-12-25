package org.pawtrace.core.domain.interval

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
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandId
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.ChannelRef
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class IntervalKeeperTest {
    private val collar = Samples.NODE
    private val own = TrackerIntervals(60, 30)
    private val fast = TrackerIntervals(15, 5)
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository(positions)
    private val nala = Samples.subject("Nala").copy(overrides = SubjectOverrides(outingModeEnabled = true))
    private val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(nala.id))
    private var answered = 0L
    private var packets = 0L

    private val TestScope.now get() = Samples.START + testScheduler.currentTime.milliseconds

    private suspend fun TestScope.keeper(publicChannels: Set<Int> = emptySet()): IntervalKeeper {
        val clock = Clock { now }
        subjects.saveSpecies(Samples.DOG)
        subjects.save(nala)
        nodes.update(Node(collar))
        nodes.assign(nala.id, collar, Samples.START)
        connect(publicChannels)
        val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
        val scheduler =
            CommandScheduler(
                mesh,
                commands,
                intervals,
                settings,
                clock,
                MaskingLogger(SecretMasker()) {
                },
                DefaultProtocolProfile.value,
                nodePins(),
            )
        val inputs = IntervalInputs(animals, nodes, outings, settings)
        val keeper = IntervalKeeper(inputs, intervals, scheduler, commands, mesh, clock)
        backgroundScope.launch { scheduler.run() }
        backgroundScope.launch { keeper.run() }
        runCurrent()
        return keeper
    }

    private fun connect(publicChannels: Set<Int> = emptySet()) {
        val info = GatewayInfo(NodeNum(9), "2.7.15", publicChannels = publicChannels)
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
    }

    /** The gateway numbers its commands from 1. */
    private suspend fun TestScope.answer(says: TrackerIntervals) {
        mesh.events.emit(MeshEvent.IntervalsReported(collar, says))
        end(CommandStatus.ANSWERED)
    }

    private suspend fun TestScope.end(
        status: CommandStatus,
        error: AppError? = null,
    ) {
        mesh.events.emit(MeshEvent.CommandResult(CommandHandle(CommandId(++answered), collar), status, error))
        runCurrent()
    }

    private suspend fun TestScope.hear(channel: Int = 0) {
        val fix = Samples.fix(minute = 0, subject = nala.id, packetId = ++packets)
        positions.ingest(fix.copy(fixTime = now, rxTime = now, channel = ChannelRef(channel)))
        nodes.update(Node(collar, lastHeardAt = now))
        runCurrent()
    }

    private suspend fun state() = intervals.states.first().singleOrNull()

    @Test
    fun `a search reads, changes, confirms, and ends by itself`() =
        runTest {
            keeper().startSearch(collar)
            runCurrent()
            assertEquals(listOf(collar), mesh.intervalReads)
            assertEquals(emptyList(), mesh.intervalChanges)
            answer(own)
            assertEquals(listOf(collar to fast), mesh.intervalChanges)
            answer(fast)
            assertEquals(IntervalStatus.CONFIRMED, state()?.status)
            advanceTimeBy(30.minutes + 1.seconds)
            assertEquals(collar to own, mesh.intervalChanges.last())
            assertEquals(IntervalStatus.RESTORING, state()?.status)
            answer(own)
            assertEquals(IntervalProfile.NORMAL to IntervalStatus.CONFIRMED, state()?.run { profile to status })
        }

    @Test
    fun `a search that ends before the collar answers leaves nothing behind`() =
        runTest {
            val keeper = keeper()
            keeper.startSearch(collar)
            keeper.stopSearch(collar)
            runCurrent()
            assertNull(state())
            assertEquals(AppResult.Ok(Unit), keeper.stopSearch(collar))
            assertEquals(emptyList(), mesh.intervalChanges)
        }

    @Test
    fun `an outing changes the collars that the user chose, and gives them back`() =
        runTest {
            keeper()
            outings.start(outing)
            runCurrent()
            answer(own)
            assertEquals(listOf(collar to TrackerIntervals(30, 15)), mesh.intervalChanges)
            answer(TrackerIntervals(30, 15))
            assertEquals(IntervalProfile.OUTING, state()?.profile)
            outings.finish(outing.id, now)
            runCurrent()
            answer(own)
            assertEquals(IntervalProfile.NORMAL to IntervalStatus.CONFIRMED, state()?.run { profile to status })
        }

    @Test
    fun `an outing without its mode does not touch the collars`() =
        runTest {
            keeper()
            subjects.save(nala.copy(overrides = SubjectOverrides(outingModeEnabled = false)))
            runCurrent()
            outings.start(outing)
            runCurrent()
            assertNull(state())
            assertEquals(emptyList(), mesh.intervalReads)
        }

    @Test
    fun `the user can turn the outing mode on and off in the middle of an outing`() =
        runTest {
            keeper()
            subjects.save(nala.copy(overrides = SubjectOverrides()))
            outings.start(outing)
            runCurrent()
            assertNull(state())
            subjects.save(nala)
            runCurrent()
            answer(own)
            answer(TrackerIntervals(30, 15))
            assertEquals(IntervalProfile.OUTING to IntervalStatus.CONFIRMED, state()?.run { profile to status })
            subjects.save(nala.copy(overrides = SubjectOverrides()))
            runCurrent()
            assertEquals(collar to own, mesh.intervalChanges.last())
        }

    @Test
    fun `in a public channel it does not start, and it says why`() =
        runTest {
            val keeper = keeper(publicChannels = setOf(1))
            hear(channel = 1)
            assertEquals(AppResult.Err(AppError.PublicChannel), keeper.startSearch(collar))
            outings.start(outing)
            runCurrent()
            assertEquals(emptyList(), mesh.intervalReads)
            advanceTimeBy(1.seconds)
            hear(channel = 0)
            assertEquals(AppResult.Ok(Unit), keeper.startSearch(collar))
        }

    @Test
    fun `a collar that does not accept orders is not asked again until the user wants`() =
        runTest {
            val keeper = keeper()
            keeper.startSearch(collar)
            runCurrent()
            end(CommandStatus.FAILED, AppError.NotAuthorized)
            repeat(3) {
                advanceTimeBy(61.seconds)
                hear()
            }
            assertEquals(1, mesh.intervalReads.size)
            keeper.startSearch(collar)
            runCurrent()
            assertEquals(2, mesh.intervalReads.size)
        }

    @Test
    fun `without a gateway it waits, and nothing counts as a try`() =
        runTest {
            val keeper = keeper()
            mesh.connectionState.value = ConnectionState.Idle
            assertEquals(AppResult.Ok(Unit), keeper.startSearch(collar))
            advanceTimeBy(10.minutes)
            assertEquals(0, state()?.attempts)
            connect()
            runCurrent()
            assertEquals(listOf(collar), mesh.intervalReads)
        }

    @Test
    fun `the pace of the positions confirms a change whose answer was lost`() =
        runTest {
            keeper().startSearch(collar)
            runCurrent()
            answer(own)
            repeat(settings.settings.first()[Defaults.FRESH_OBSERVED_INTERVAL_FIXES]) {
                hear()
                advanceTimeBy(15.seconds)
            }
            assertEquals(IntervalStatus.CONFIRMED, state()?.status)
            assertNotNull(state()?.confirmedAt)
        }

    @Test
    fun `what was left when the app died goes on`() =
        runTest {
            intervals.save(
                IntervalState(
                    node = collar,
                    profile = IntervalProfile.SEARCH,
                    requested = fast,
                    requestedAt = Samples.START - 60.minutes,
                    status = IntervalStatus.CONFIRMED,
                    original = own,
                    written = setOf(fast),
                    expiresAt = Samples.START - 30.minutes,
                ),
            )
            keeper()
            assertEquals(listOf(collar to own), mesh.intervalChanges)
        }
}
