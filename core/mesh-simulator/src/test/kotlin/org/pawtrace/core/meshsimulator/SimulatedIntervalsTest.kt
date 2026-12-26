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
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.command.CommandType
import org.pawtrace.core.domain.ingestion.IngestionPipeline
import org.pawtrace.core.domain.ingestion.PositionAttribution
import org.pawtrace.core.domain.interval.IntervalInputs
import org.pawtrace.core.domain.interval.IntervalKeeper
import org.pawtrace.core.domain.interval.IntervalProfile
import org.pawtrace.core.domain.interval.IntervalProfile.NORMAL
import org.pawtrace.core.domain.interval.IntervalProfile.OUTING
import org.pawtrace.core.domain.interval.IntervalProfile.SEARCH
import org.pawtrace.core.domain.interval.IntervalState
import org.pawtrace.core.domain.interval.IntervalStatus
import org.pawtrace.core.domain.interval.IntervalStatus.CONFIRMED
import org.pawtrace.core.domain.interval.IntervalStatus.DESYNCED
import org.pawtrace.core.domain.interval.IntervalStatus.PENDING
import org.pawtrace.core.domain.interval.IntervalStatus.RESTORING
import org.pawtrace.core.domain.mesh.TrackerIntervals
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.SubjectOverrides
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** All the transitions of SDD §9.8, from the button to the packets of the collar and back (RF-ACT-03). */
@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedIntervalsTest {
    private val collar = NodeNum(1001)
    private val own = TrackerIntervals(60, 30)
    private val settings = InMemorySettingsRepository()
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val outings = InMemoryOutingRepository(positions)
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val nala = Samples.subject("Nala").copy(overrides = SubjectOverrides(outingModeEnabled = true))

    private class Bench(
        val keeper: IntervalKeeper,
        val outings: OutingKeeper,
        val animals: AnimalRecords,
    )

    /** A collar that speaks every minute and answers in 3 s, except between two minutes. */
    private suspend fun TestScope.bench(
        lostFrom: Int = 1_000,
        lostUntil: Int = 1_001,
        publicChannels: String = "",
    ): Bench {
        val json =
            """
            {
              "id": "test", "seed": 1,
              "gateway": {
                "nodeNum": 1, "longName": "Gateway", "firmware": "2.7.0", "publicChannels": [$publicChannels]
              },
              "user": { "start": [42.65, 0.51] },
              "nodes": [
                { "nodeNum": 1001, "longName": "Nala",
                  "events": [
                    { "type": "signal_loss", "atSec": ${lostFrom * 60}, "durationSec": ${(lostUntil - lostFrom) * 60} }
                  ] }
              ],
              "commandResponses": { "writeConfig": { "delaySec": [3, 3] } }
            }
            """
        val clock = Clock { Samples.START + testScheduler.currentTime.milliseconds }
        val logger = MaskingLogger(SecretMasker()) {}
        subjects.saveSpecies(Samples.DOG)
        subjects.save(nala)
        nodes.update(Node(collar))
        nodes.assign(nala.id, collar, Samples.START)
        val gateway = SimulatedMeshGateway(backgroundScope, clock, ScenarioReader { json })
        val attribution = PositionAttribution(nodes, outings, groupChannel = { null })
        val pipeline = IngestionPipeline(positions, nodes, InMemoryTelemetryRepository(), attribution, settings, logger)
        val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
        val scheduler =
            CommandScheduler(
                gateway,
                commands,
                intervals,
                settings,
                clock,
                logger,
                DefaultProtocolProfile.value,
                nodePins(),
            )
        val inputs = IntervalInputs(animals, nodes, outings, settings)
        val keeper = IntervalKeeper(inputs, intervals, scheduler, commands, gateway, clock)
        backgroundScope.launch { pipeline.run(gateway.events) }
        backgroundScope.launch { scheduler.run() }
        backgroundScope.launch { keeper.run() }
        runCurrent()
        assertIs<AppResult.Ok<*>>(gateway.connect(GatewayTarget.Simulated("test"), DefaultProtocolProfile.value))
        return Bench(keeper, OutingKeeper(outings, settings, clock), animals)
    }

    private suspend fun TestScope.state(): IntervalState? {
        runCurrent()
        return intervals.states.first().singleOrNull()
    }

    private suspend fun TestScope.assertState(
        profile: IntervalProfile,
        status: IntervalStatus,
    ) = assertEquals(profile to status, state()?.let { it.profile to it.status })

    /** How many positions arrive in the next ten minutes. */
    private suspend fun TestScope.heardInTenMinutes(): Int {
        val before = positions.count()
        advanceTimeBy(10.minutes)
        return positions.count() - before
    }

    private suspend fun InMemoryPositionRepository.count() = (recent(collar, Int.MAX_VALUE) as AppResult.Ok).value.size

    @Test
    fun `normal, search, restoring, normal`() =
        runTest {
            val bench = bench()
            bench.keeper.startSearch(collar)
            assertState(SEARCH, PENDING)
            advanceTimeBy(7.seconds)
            assertState(SEARCH, CONFIRMED)
            assertEquals(own, state()?.original)
            assertEquals(40, heardInTenMinutes())
            val animal =
                bench.animals.all
                    .first()
                    .single()
            assertEquals(15.seconds, animal.pace(settings.settings.first()).interval)
            bench.keeper.stopSearch(collar)
            assertState(NORMAL, RESTORING)
            advanceTimeBy(4.seconds)
            assertState(NORMAL, CONFIRMED)
            assertEquals(10, heardInTenMinutes())
        }

    @Test
    fun `normal, outing, search until its time ends, outing, normal`() =
        runTest {
            val bench = bench()
            val outing = (bench.outings.start("Ordesa", setOf(nala.id)) as AppResult.Ok).value
            advanceTimeBy(7.seconds)
            assertState(OUTING, CONFIRMED)
            assertEquals(20, heardInTenMinutes())
            bench.keeper.startSearch(collar)
            assertState(SEARCH, PENDING)
            advanceTimeBy(4.seconds)
            assertState(SEARCH, CONFIRMED)
            // Nobody turns it off.
            advanceTimeBy(30.minutes - 4.seconds)
            assertState(OUTING, RESTORING)
            advanceTimeBy(4.seconds)
            assertState(OUTING, CONFIRMED)
            assertEquals(20, heardInTenMinutes())
            bench.outings.finish(outing)
            assertState(NORMAL, RESTORING)
            advanceTimeBy(4.seconds)
            assertState(NORMAL, CONFIRMED)
            assertEquals(own, state()?.requested)
        }

    @Test
    fun `a collar out of range goes back when it is heard again`() =
        runTest {
            val bench = bench(lostFrom = 5, lostUntil = 60)
            bench.keeper.startSearch(collar)
            advanceTimeBy(30.minutes)
            assertState(NORMAL, RESTORING)
            assertFalse(checkNotNull(state()).isOutOfSync)
            // One try and five more, each one a minute later.
            advanceTimeBy(6.minutes)
            assertState(NORMAL, DESYNCED)
            assertTrue(checkNotNull(state()).isOutOfSync)
            val attempts = state()?.attempts
            assertEquals(6, attempts)
            // While it is not heard, there is nobody to talk to.
            advanceTimeBy(23.minutes)
            assertEquals(attempts, state()?.attempts)
            // It is still fast, so it says something in the first seconds.
            advanceTimeBy(1.minutes + 20.seconds)
            assertState(NORMAL, CONFIRMED)
            assertFalse(checkNotNull(state()).isOutOfSync)
            assertEquals(10, heardInTenMinutes())
        }

    @Test
    fun `a search for a collar that is already out of range starts when it comes back`() =
        runTest {
            val bench = bench(lostFrom = 0, lostUntil = 10)
            bench.keeper.startSearch(collar)
            advanceTimeBy(10.minutes)
            assertState(SEARCH, PENDING)
            // Only the first one went into the void.
            assertEquals(1, state()?.attempts)
            advanceTimeBy(1.minutes + 10.seconds)
            assertState(SEARCH, CONFIRMED)
        }

    @Test
    fun `in a public channel nothing is sent`() =
        runTest {
            val bench = bench(publicChannels = "0")
            assertEquals(AppResult.Err(AppError.PublicChannel), bench.keeper.startSearch(collar))
            bench.outings.start("Ordesa", setOf(nala.id))
            advanceTimeBy(5.minutes)
            assertState(OUTING, PENDING)
            assertEquals(emptyList(), commands.latest(collar).first())
        }

    @Test
    fun `a collar that nobody touches never hears from the app`() =
        runTest {
            bench()
            advanceTimeBy(60.minutes)
            assertNull(state())
            assertEquals(emptyList(), commands.latest(collar).first().map { it.type } - CommandType.REQUEST_POSITION)
        }
}
