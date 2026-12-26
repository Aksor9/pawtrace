package org.pawtrace.core.domain.search

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.command.CollarControl
import org.pawtrace.core.domain.command.CommandScheduler
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.hardware.JsonHardwareRegistry
import org.pawtrace.core.domain.protocol.DefaultProtocolProfile
import org.pawtrace.core.domain.settings.Defaults
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryCommandRepository
import org.pawtrace.core.testing.fake.InMemoryIntervalRepository
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.nodePins
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class AnimalSearchTest {
    private val clock = FakeClock(Samples.START)
    private val subjects = InMemorySubjectRepository()
    private val nodes = InMemoryNodeRepository()
    private val positions = InMemoryPositionRepository(nodes)
    private val settings = InMemorySettingsRepository()
    private val phone = FakeLocationSource()
    private val mesh = FakeMeshGateway()
    private val commands = InMemoryCommandRepository()
    private val intervals = InMemoryIntervalRepository()
    private val animals = AnimalRecords(subjects, nodes, positions, intervals, settings)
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
    private val search =
        AnimalSearch(
            SubjectStatusMonitor(animals, InMemoryAlertRepository(), settings, clock),
            SubjectTracks(subjects, positions, settings, clock),
            UserLocator(phone, mesh, positions, FakeBatterySaver(), settings, clock),
            CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock),
            mesh,
            settings,
            clock,
        )
    private val luna = Samples.subject("Luna")
    private val there = Geodesy.destination(Samples.PLACE, 90.0, 300.0)

    private suspend fun lunaExists() {
        subjects.saveSpecies(Samples.DOG)
        subjects.save(luna)
    }

    private fun TestScope.look(): () -> AnimalSight? {
        var last: AnimalSight? = null
        backgroundScope.launch { search.sight(luna.id, LocationUse.MAP).collect { last = it } }
        return {
            runCurrent()
            last
        }
    }

    @Test
    fun `it says how far the animal is and which way`() =
        runTest {
            lunaExists()
            val sight = look()
            positions.ingest(Samples.fix(0, subject = luna.id, packetId = 1).copy(position = there))
            assertNull(assertNotNull(sight()).distanceM)
            assertNull(sight()?.bearingDeg)
            phone.deliver(UserLocation(Samples.PLACE, clock.now()))
            assertEquals(300.0, assertNotNull(sight()?.distanceM), absoluteTolerance = 0.1)
            assertEquals(90.0, assertNotNull(sight()?.bearingDeg), absoluteTolerance = 0.1)
            assertEquals(listOf(there), sight()?.track)
        }

    @Test
    fun `it says how much higher the animal is, if both heights are known`() =
        runTest {
            lunaExists()
            val sight = look()
            positions.ingest(Samples.fix(0, subject = luna.id, packetId = 1).copy(altitudeM = 1_540))
            phone.deliver(UserLocation(Samples.PLACE, clock.now()))
            assertNull(assertNotNull(sight()).heightAboveUserM)
            phone.deliver(UserLocation(Samples.PLACE, clock.now(), altitudeM = 1_500.5))
            assertEquals(39.5, sight()?.heightAboveUserM)
        }

    /** Luna wears a collar with a buzzer, and has walked to the east for three minutes, until [there]. */
    private suspend fun lunaWalks(reception: Reception = Reception(8f, -100, 0)) {
        lunaExists()
        nodes.update(Node(Samples.NODE, hwModel = "TRACKER_T1000_E"))
        nodes.assign(luna.id, Samples.NODE, clock.now())
        mesh.connect(GatewayTarget.Simulated("walk"), DefaultProtocolProfile.value)
        for (minute in 0..3) {
            val place = Geodesy.destination(Samples.PLACE, 90.0, minute * 100.0)
            val fix = Samples.fix(minute, subject = luna.id, packetId = minute + 1L)
            positions.ingest(fix.copy(position = place, reception = reception))
        }
        clock.advanceBy(3.minutes)
    }

    @Test
    fun `it says where the animal was going and how its collar is heard`() =
        runTest {
            lunaWalks()
            val seen = assertNotNull(look()())
            assertEquals(90.0, assertIs<Movement.Towards>(seen.movement).directionDeg, absoluteTolerance = 0.1)
            assertIs<CollarSignal.Direct>(seen.signal)
            assertEquals(Samples.fix(3).rxTime, seen.lastHeardAt)
        }

    @Test
    fun `the positions of the animal that wore the collar before are not its way`() =
        runTest {
            lunaWalks()
            val other = Samples.subject("Nala")
            subjects.save(other)
            nodes.unassign(Samples.NODE, clock.now())
            nodes.assign(other.id, Samples.NODE, clock.now())
            var last: AnimalSight? = null
            backgroundScope.launch { search.sight(other.id, LocationUse.MAP).collect { last = it } }
            runCurrent()
            assertNull(assertNotNull(last).movement)
        }

    @Test
    fun `a silent collar needs a high place, and then the last position`() =
        runTest {
            lunaWalks()
            val sight = look()
            assertEquals(emptyList(), sight()?.advice)
            clock.advanceBy(4.minutes)
            phone.deliver(UserLocation(Samples.PLACE, clock.now()))
            assertEquals(emptyList(), sight()?.advice, "Not yet")
            clock.advanceBy(1.minutes)
            phone.deliver(UserLocation(Samples.PLACE, clock.now()))
            assertEquals(listOf(SearchAdvice.CLIMB, SearchAdvice.GO_TO_LAST_POSITION), sight()?.advice)
            phone.deliver(UserLocation(there, clock.now(), accuracyM = 8.0))
            assertEquals(true, sight()?.isThere)
            assertEquals(listOf(SearchAdvice.CLIMB, SearchAdvice.FOLLOW_ITS_WAY), sight()?.advice)
        }

    @Test
    fun `without its way, the user looks around at the last position`() =
        runTest {
            lunaWalks()
            settings.set(Defaults.SEARCH_MOVEMENT_MIN_FIXES, 10)
            val sight = look()
            clock.advanceBy(10.minutes)
            assertEquals(listOf(SearchAdvice.CLIMB, SearchAdvice.GO_TO_LAST_POSITION), sight()?.advice)
            phone.deliver(UserLocation(there, clock.now()))
            assertEquals(listOf(SearchAdvice.CLIMB, SearchAdvice.LOOK_AROUND), sight()?.advice)
        }

    @Test
    fun `close to a collar that is heard, the sound and the signal help more`() =
        runTest {
            lunaWalks()
            val sight = look()
            assertEquals(emptyList(), sight()?.advice)
            phone.deliver(UserLocation(Geodesy.destination(there, 0.0, 80.0), clock.now()))
            assertEquals(listOf(SearchAdvice.RING, SearchAdvice.FOLLOW_SIGNAL), sight()?.advice)
            phone.deliver(UserLocation(there, clock.now()))
            assertEquals(
                listOf(SearchAdvice.RING, SearchAdvice.FOLLOW_SIGNAL, SearchAdvice.LOOK_AROUND),
                sight()?.advice,
            )
        }

    @Test
    fun `a strong signal means close, also without the position of the user`() =
        runTest {
            lunaWalks(Reception(12f, -60, 0))
            assertEquals(listOf(SearchAdvice.RING, SearchAdvice.FOLLOW_SIGNAL), look()()?.advice)
        }

    @Test
    fun `without the gateway the first thing is to connect it`() =
        runTest {
            lunaWalks()
            val sight = look()
            assertEquals(true, sight()?.isConnected)
            mesh.disconnect()
            assertEquals(listOf(SearchAdvice.CONNECT), sight()?.advice)
        }

    @Test
    fun `what can be asked is that of the collar that it wears now`() =
        runTest {
            lunaExists()
            val sight = look()
            assertNull(assertNotNull(sight()).controls)
            nodes.update(Node(Samples.NODE, hwModel = "TRACKER_T1000_E"))
            nodes.assign(luna.id, Samples.NODE, clock.now())
            assertEquals(Samples.NODE, sight()?.controls?.collar)
            assertEquals(true, sight()?.controls?.hasBuzzer)
            nodes.unassign(Samples.NODE, clock.now())
            assertNull(assertNotNull(sight()).controls)
        }

    @Test
    fun `an archived animal is not there`() =
        runTest {
            lunaExists()
            val sight = look()
            assertNotNull(sight())
            subjects.save(luna.copy(archived = true))
            assertNull(sight())
            assertNull(search.sight(luna.id, LocationUse.NAVIGATION).first())
        }
}
