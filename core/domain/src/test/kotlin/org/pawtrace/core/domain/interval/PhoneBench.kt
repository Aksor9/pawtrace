package org.pawtrace.core.domain.interval

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.mesh.CollarOrder
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.AnimalRecords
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** What reaches whom. */
internal enum class Reach {
    BOTH,

    /** The orders do not arrive. */
    NONE,

    /** The orders arrive, and the answers are lost. */
    ONLY_ORDERS,
}

/** How a collar really works, whatever each app believes. */
internal class RealCollar(
    val own: TrackerIntervals,
) {
    val num: NodeNum = Samples.NODE
    var intervals: TrackerIntervals = own
}

/** The app of a phone with its own gateway, which can change the pace of a [collar]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PhoneBench(
    private val scope: TestScope,
    private val collar: RealCollar,
) {
    private val clock = Clock { Samples.START + scope.testScheduler.currentTime.milliseconds }
    private val nala = Samples.subject("Nala").copy(overrides = SubjectOverrides(outingModeEnabled = true))
    private val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(nala.id))
    private val fake = FakeMeshGateway()
    private val received = Channel<CommandHandle>(Channel.UNLIMITED)

    /** Everything that it is asked reaches the collar, or not. */
    private val mesh =
        object : MeshGateway by fake {
            override suspend fun administer(
                node: NodeNum,
                order: CollarOrder,
            ): AppResult<CommandHandle> =
                fake.administer(node, order).also { command ->
                    receive(command) {
                        val isGood = order is CollarOrder.ChangeIntervals && order.canReplace(collar.intervals)
                        if (isGood) collar.intervals = order.intervals
                    }
                }
        }
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository(positions)
    private val commands = InMemoryCommandRepository()
    private var packets = 0L
    val intervals = InMemoryIntervalRepository()
    val settings = InMemorySettingsRepository()
    private val scheduler =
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
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
    val keeper =
        IntervalKeeper(
            IntervalInputs(animals, nodes, outings, settings),
            intervals,
            scheduler,
            commands,
            mesh,
            clock,
        )
    var reach = Reach.BOTH

    /** @param agreed what whoever set up the collar said. */
    suspend fun setUp(agreed: TrackerIntervals? = null) {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(nala)
        nodes.update(Node(collar.num))
        nodes.assign(nala.id, collar.num, Samples.START)
        fake.connectionState.value =
            ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(NodeNum(9), "2.7.15"))
        agreed?.let { nodes.saveCollar(Samples.owned(collar.num, clock.now(), it)) }
        scope.backgroundScope.launch { scheduler.run() }
        scope.backgroundScope.launch { keeper.run() }
        scope.backgroundScope.launch { for (command in received) answer(command) }
        scope.runCurrent()
    }

    private fun receive(
        command: AppResult<CommandHandle>,
        effect: () -> Unit,
    ) {
        if (reach == Reach.NONE || command !is AppResult.Ok) return
        effect()
        if (reach == Reach.BOTH) received.trySend(command.value)
    }

    private suspend fun answer(command: CommandHandle) {
        fake.events.emit(MeshEvent.IntervalsReported(collar.num, collar.intervals))
        fake.events.emit(MeshEvent.CommandResult(command, CommandStatus.ANSWERED))
    }

    suspend fun startOuting() = outings.start(outing)

    suspend fun endOuting() = outings.finish(outing.id, clock.now())

    suspend fun endSearch(isTurnedOff: Boolean = true) {
        if (isTurnedOff) keeper.stopSearch(collar.num) else scope.advanceTimeBy(30.minutes)
    }

    suspend fun state(): IntervalState? = intervals.states.first().singleOrNull()

    /** The phone hears that the collar is there. */
    suspend fun hear() {
        if (reach == Reach.BOTH) nodes.update(Node(collar.num, lastHeardAt = clock.now()))
    }

    /** The phone hears where the collar is. */
    suspend fun locate() {
        if (reach != Reach.BOTH) return
        val fix = Samples.fix(0, subject = nala.id)
        positions.ingest(
            fix.copy(nodeNum = collar.num, fixTime = clock.now(), rxTime = clock.now(), packetId = ++packets),
        )
        hear()
    }
}
