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
import org.pawtrace.core.domain.tracking.AnimalRecords
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.SubjectTracks
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.Node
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
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
        CommandScheduler(mesh, commands, intervals, settings, clock, MaskingLogger(SecretMasker()) {})
    private val search =
        AnimalSearch(
            SubjectStatusMonitor(animals, InMemoryAlertRepository(), settings, clock),
            SubjectTracks(subjects, positions, settings, clock),
            UserLocator(phone, mesh, positions, FakeBatterySaver(), settings, clock),
            CollarControl(scheduler, commands, nodes, JsonHardwareRegistry(), clock),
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
