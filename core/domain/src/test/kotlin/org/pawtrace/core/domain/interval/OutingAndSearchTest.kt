package org.pawtrace.core.domain.interval

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.Clock
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.mesh.CommandHandle
import org.pawtrace.core.domain.mesh.CommandStatus
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.mesh.MeshEvent
import org.pawtrace.core.domain.mesh.MeshGateway
import org.pawtrace.core.domain.mesh.TrackerIntervals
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
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * An outing and a search that overlap in every possible order, with a collar that does not always hear and is not
 * always heard. In the end, it always has its own intervals (RF-ACT-07).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingAndSearchTest {
    private enum class Step { OUTING_STARTS, OUTING_ENDS, SEARCH_STARTS, SEARCH_ENDS }

    private enum class Reach {
        BOTH,

        /** The orders do not arrive. */
        NONE,

        /** The orders arrive, and the answers are lost. */
        ONLY_ORDERS,
    }

    private val orders: List<List<Step>> =
        permutations(Step.entries).filter { order ->
            order.indexOf(Step.OUTING_STARTS) < order.indexOf(Step.OUTING_ENDS) &&
                order.indexOf(Step.SEARCH_STARTS) < order.indexOf(Step.SEARCH_ENDS)
        }

    private fun <T> permutations(all: List<T>): List<List<T>> =
        if (all.isEmpty()) listOf(all) else all.flatMap { one -> permutations(all - one).map { listOf(one) + it } }

    /** How far the collar is in each step. */
    private fun reaches(steps: Int): List<List<Reach>> =
        if (steps == 0) {
            listOf(emptyList())
        } else {
            reaches(steps - 1).flatMap { before -> Reach.entries.map { before + it } }
        }

    @TestFactory
    fun `each order ends with the intervals of the collar`(): List<DynamicTest> =
        orders.flatMap { order ->
            listOf(true, false).map { isTurnedOff ->
                val end = if (isTurnedOff) "turned off" else "over by itself"
                dynamicTest("${order.joinToString()}, with a search that is $end") {
                    for (reaches in reaches(order.size)) {
                        play(order, reaches, isTurnedOff, own = TrackerIntervals(60, 30))
                    }
                }
            }
        }

    @TestFactory
    fun `a collar that is faster than an outing is never made slower`(): List<DynamicTest> =
        orders.map { order ->
            dynamicTest(order.joinToString()) {
                play(order, order.map { Reach.BOTH }, isTurnedOff = true, own = TrackerIntervals(20, 10))
            }
        }

    private fun play(
        order: List<Step>,
        reaches: List<Reach>,
        isTurnedOff: Boolean,
        own: TrackerIntervals,
    ) = runTest {
        val bench = Bench(this, own)
        bench.setUp()
        val story = "$order with $reaches"
        var isOut = false
        var isSearched = false
        order.zip(reaches).forEach { (step, reach) ->
            bench.reach = reach
            when (step) {
                Step.OUTING_STARTS -> bench.startOuting().also { isOut = true }
                Step.OUTING_ENDS -> bench.endOuting().also { isOut = false }
                Step.SEARCH_STARTS -> bench.keeper.startSearch(COLLAR).also { isSearched = true }
                Step.SEARCH_ENDS -> bench.endSearch(isTurnedOff).also { isSearched = false }
            }
            bench.goOn()
            val wanted =
                when {
                    isSearched -> IntervalProfile.SEARCH
                    isOut -> IntervalProfile.OUTING
                    else -> IntervalProfile.NORMAL
                }
            bench.check(wanted, "$step of $story")
        }
        bench.reach = Reach.BOTH
        bench.goOn()
        bench.check(IntervalProfile.NORMAL, "In the end of $story")
    }

    private class Bench(
        private val scope: TestScope,
        private val own: TrackerIntervals,
    ) {
        private val clock = Clock { Samples.START + scope.testScheduler.currentTime.milliseconds }
        private val nala = Samples.subject("Nala").copy(overrides = SubjectOverrides(outingModeEnabled = true))
        private val outing = Outing(OutingId("1"), "Ordesa", Samples.START, subjects = setOf(nala.id))
        private val fake = FakeMeshGateway()
        private val received = Channel<Pair<CommandHandle, TrackerIntervals?>>(Channel.UNLIMITED)

        /** Everything that it is asked reaches the collar, or not. */
        private val mesh =
            object : MeshGateway by fake {
                override suspend fun readIntervals(node: NodeNum): AppResult<CommandHandle> =
                    fake.readIntervals(node).also { receive(it, null) }

                override suspend fun changeIntervals(
                    node: NodeNum,
                    intervals: TrackerIntervals,
                ): AppResult<CommandHandle> = fake.changeIntervals(node, intervals).also { receive(it, intervals) }
            }
        private val subjects = InMemorySubjectRepository()
        private val nodes = InMemoryNodeRepository()
        private val positions = InMemoryPositionRepository(nodes)
        private val outings = InMemoryOutingRepository(positions)
        private val intervals = InMemoryIntervalRepository()
        private val commands = InMemoryCommandRepository()
        private val settings = InMemorySettingsRepository()
        private val scheduler =
            CommandScheduler(mesh, commands, intervals, settings, clock, MaskingLogger(SecretMasker()) {})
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

        /** How the collar really works. */
        private var real = own
        var reach = Reach.BOTH

        suspend fun setUp() {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            nodes.update(Node(COLLAR))
            nodes.assign(nala.id, COLLAR, Samples.START)
            fake.connectionState.value =
                ConnectionState.Ready(GatewayTarget.Simulated("walk"), GatewayInfo(NodeNum(9), "2.7.15"))
            scope.backgroundScope.launch { scheduler.run() }
            scope.backgroundScope.launch { keeper.run() }
            scope.backgroundScope.launch { for ((command, _) in received) answer(command) }
            scope.runCurrent()
        }

        private fun receive(
            command: AppResult<CommandHandle>,
            change: TrackerIntervals?,
        ) {
            if (reach == Reach.NONE || command !is AppResult.Ok) return
            if (change != null) real = change
            if (reach == Reach.BOTH) received.trySend(command.value to change)
        }

        private suspend fun answer(command: CommandHandle) {
            fake.events.emit(MeshEvent.IntervalsReported(COLLAR, real))
            fake.events.emit(MeshEvent.CommandResult(command, CommandStatus.ANSWERED))
        }

        suspend fun startOuting() = outings.start(outing)

        suspend fun endOuting() = outings.finish(outing.id, clock.now())

        suspend fun endSearch(isTurnedOff: Boolean) {
            if (isTurnedOff) keeper.stopSearch(COLLAR) else scope.advanceTimeBy(30.minutes)
        }

        /** Long enough to try again, if the collar is heard. */
        suspend fun goOn() {
            repeat(2) {
                scope.advanceTimeBy(61.seconds)
                if (reach == Reach.BOTH) nodes.update(Node(COLLAR, lastHeardAt = clock.now()))
                scope.runCurrent()
            }
        }

        suspend fun check(
            wanted: IntervalProfile,
            story: String,
        ) {
            val state = intervals.states.first().singleOrNull()
            assertEquals(wanted, state?.profile ?: IntervalProfile.NORMAL, story)
            // Whatever the app believes is true.
            if (state == null || state.status == IntervalStatus.CONFIRMED) {
                assertEquals(state?.requested ?: own, real, "What the app says. $story")
            }
            if (reach == Reach.BOTH) {
                assertEquals(IntervalStatus.CONFIRMED, state?.status ?: IntervalStatus.CONFIRMED, story)
                assertEquals(wanted.intervals(), real, story)
            }
        }

        private fun IntervalProfile.intervals() =
            when (this) {
                IntervalProfile.NORMAL -> own
                IntervalProfile.OUTING -> listOf(own, TrackerIntervals(30, 15)).minBy { it.positionSec }
                IntervalProfile.SEARCH -> TrackerIntervals(15, 5)
            }
    }

    private companion object {
        val COLLAR = Samples.NODE
    }
}
