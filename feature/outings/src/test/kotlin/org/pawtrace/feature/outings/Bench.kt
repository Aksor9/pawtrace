package org.pawtrace.feature.outings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.pawtrace.core.common.MaskingLogger
import org.pawtrace.core.common.SecretMasker
import org.pawtrace.core.domain.activity.ActivityKeeper
import org.pawtrace.core.domain.activity.LiveActivity
import org.pawtrace.core.domain.activity.RouteBook
import org.pawtrace.core.domain.mesh.ConnectionState
import org.pawtrace.core.domain.mesh.GatewayInfo
import org.pawtrace.core.domain.outing.OutingChecks
import org.pawtrace.core.domain.outing.OutingJournal
import org.pawtrace.core.domain.outing.OutingKeeper
import org.pawtrace.core.domain.outing.OutingMode
import org.pawtrace.core.domain.range.RangeBook
import org.pawtrace.core.domain.repository.SubjectRepository
import org.pawtrace.core.domain.tracking.GatewayMonitor
import org.pawtrace.core.domain.tracking.SubjectStatusMonitor
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.model.GatewayTarget
import org.pawtrace.core.model.Node
import org.pawtrace.core.model.NodeNum
import org.pawtrace.core.model.Outing
import org.pawtrace.core.model.OutingId
import org.pawtrace.core.model.Reception
import org.pawtrace.core.model.Subject
import org.pawtrace.core.model.UserLocation
import org.pawtrace.core.model.UserTrackPoint
import org.pawtrace.core.testing.FakeClock
import org.pawtrace.core.testing.contract.Samples
import org.pawtrace.core.testing.fake.FakeBatterySaver
import org.pawtrace.core.testing.fake.FakeLocationSource
import org.pawtrace.core.testing.fake.FakeMeshGateway
import org.pawtrace.core.testing.fake.FakeNotifier
import org.pawtrace.core.testing.fake.FakeTerrain
import org.pawtrace.core.testing.fake.InMemoryActivityRepository
import org.pawtrace.core.testing.fake.InMemoryAlertRepository
import org.pawtrace.core.testing.fake.InMemoryMapRegionStore
import org.pawtrace.core.testing.fake.InMemoryNodeRepository
import org.pawtrace.core.testing.fake.InMemoryOutingRepository
import org.pawtrace.core.testing.fake.InMemoryPositionRepository
import org.pawtrace.core.testing.fake.InMemorySettingsRepository
import org.pawtrace.core.testing.fake.InMemorySubjectRepository
import org.pawtrace.core.testing.fake.InMemoryTelemetryRepository
import org.pawtrace.core.testing.fake.InMemoryUserTrackRepository
import org.pawtrace.core.testing.fake.SearchBench
import org.pawtrace.feature.outings.route.OutingMaps
import kotlin.time.Duration.Companion.minutes

/** Nala wears a collar, and Bimba does not. */
internal class Bench {
    val clock = FakeClock(Samples.START)
    val subjects = InMemorySubjectRepository()
    val nodes = InMemoryNodeRepository()
    val positions = InMemoryPositionRepository(nodes)
    val outings = InMemoryOutingRepository(positions)
    val alerts = InMemoryAlertRepository()
    val settings = InMemorySettingsRepository()
    val notifier = FakeNotifier()
    val phone = FakeLocationSource()
    val mesh = FakeMeshGateway()
    private val locator = UserLocator(phone, mesh, positions, FakeBatterySaver(), settings, clock)
    private val search = SearchBench(subjects, nodes, positions, mesh, settings, clock)
    private val monitor = SubjectStatusMonitor(search.animals, alerts, settings, clock)
    private val gateway = GatewayMonitor(mesh, InMemoryTelemetryRepository(), settings)

    val outingMode = outingModeOf(subjects)
    val keeper = OutingKeeper(outings, settings, clock)
    val regions = InMemoryMapRegionStore()
    val checks = OutingChecks(monitor, gateway, regions, locator, notifier, settings)
    private val track = InMemoryUserTrackRepository(outings)
    val activities = InMemoryActivityRepository(outings)
    private val terrain = FakeTerrain()
    private val live = LiveActivity(outings, positions, track, subjects, terrain, settings, clock)
    val journal = OutingJournal(outings, subjects, activities, live, alerts, clock)
    val maps = OutingMaps(RouteBook(outings, positions, track, subjects, terrain, settings, clock), regions)

    val range = RangeBook(outings, positions, track, subjects, settings)

    val nala = Samples.subject("Nala")
    val bimba = Samples.subject("Bimba")

    init {
        runBlocking {
            subjects.saveSpecies(Samples.DOG)
            subjects.save(nala)
            subjects.save(bimba)
            nodes.update(Node(COLLAR, batteryPct = 80))
            nodes.assign(nala.id, COLLAR, Samples.START)
        }
    }

    fun outingModeOf(subjects: SubjectRepository) = OutingMode(subjects, nodes, search.keeper, search.costs, settings)

    /** Nala sends where she is each minute, always from the same place unless she goes north. */
    fun hearNala(
        times: Int = 1,
        outing: OutingId? = null,
        stepM: Double = 0.0,
        climbM: Int? = null,
    ) = runBlocking {
        repeat(times) { minute ->
            val fix = Samples.fix(minute, COLLAR, nala.id, packetId = minute + 1L)
            val place = Geodesy.destination(Samples.PLACE, 0.0, minute * stepM)
            val altitude = climbM?.let { 1_200 + minute * it }
            positions.ingest(fix.copy(position = place, altitudeM = altitude ?: fix.altitudeM, outingId = outing))
        }
    }

    /** The node hears Nala's collar, which stays 30 metres behind the start, each minute a bit worse. */
    fun hearFromFar(
        times: Int,
        outing: OutingId,
        hopsAway: Int = 0,
        subject: Subject = nala,
    ) = runBlocking {
        repeat(times) { minute ->
            val fix = Samples.fix(minute, COLLAR, subject.id, packetId = minute + 1L)
            val reception = Reception(snr = 8f - minute, rssi = -80 - 2 * minute, hopsAway)
            val place = Geodesy.destination(Samples.PLACE, 270.0, 30.0)
            positions.ingest(fix.copy(position = place, reception = reception, outingId = outing))
        }
    }

    /** The user goes 80 metres every minute to the east, away from Nala. */
    fun walk(
        times: Int,
        outing: OutingId,
    ) = runBlocking {
        repeat(times) { minute ->
            val place = Geodesy.destination(Samples.PLACE, 90.0, minute * 80.0)
            track.add(UserTrackPoint(outing, UserLocation(place, Samples.START + minute.minutes)))
        }
    }

    /** The app does it when an outing ends. */
    fun compute() =
        runBlocking {
            val logger = MaskingLogger(SecretMasker()) {}
            val keeper = ActivityKeeper(activities, positions, track, subjects, terrain, settings, logger)
            val work = launch { keeper.run() }
            activities.pending().first { it.isEmpty() }
            work.cancel()
        }

    fun connect(publicChannels: Set<Int> = emptySet()) {
        val info = GatewayInfo(GATEWAY, "2.7.0", publicChannels = publicChannels)
        mesh.connectionState.value = ConnectionState.Ready(GatewayTarget.Simulated("walk"), info)
    }

    fun active(): Outing? = runBlocking { outings.active.first() }

    fun all(): List<Outing> = runBlocking { outings.outings.first() }

    private companion object {
        val COLLAR = NodeNum(1)
        val GATEWAY = NodeNum(9)
    }
}
